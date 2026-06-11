package com.example.backend.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.example.backend.dto.request.TimetableRequest;
import com.example.backend.entity.Course;
import com.example.backend.entity.Schedule;
import com.example.backend.exception.TimetableGenerationException;
import com.example.backend.exception.TimetableGenerationException.UnscheduledCourse;
import com.example.backend.repository.CourseRepo;
import com.example.backend.repository.ScheduleRepo;

import jakarta.transaction.Transactional;

@Service
public class ScheduleService {

    private final ScheduleRepo scheduleRepo;
    private final CourseRepo courseRepo;

    public ScheduleService(ScheduleRepo scheduleRepo, CourseRepo courseRepo) {
        this.scheduleRepo = scheduleRepo;
        this.courseRepo = courseRepo;
    }

    public List<Schedule> getSchedule(String semester, String academicYear) {
        if (academicYear != null && !academicYear.isEmpty()) {
            return scheduleRepo.findBySemesterAndAcademicYear(semester, academicYear);
        }
        return scheduleRepo.findBySemester(semester);
    }

    @Transactional
    public List<Schedule> generateTimetable(TimetableRequest request) {
        // 1. Clear existing schedule for the semester and academic year
        String academicYear = request.getAcademicYear();
        scheduleRepo.deleteBySemesterAndAcademicYear(request.getSemester(), academicYear);

        // 2. Fetch all courses and sort by ID for deterministic ordering
        List<Course> courses = new ArrayList<>(courseRepo.findAllById(request.getCourseIds()));
        courses.sort(Comparator.comparingLong(Course::getId));

        // 3. Deterministic day selection (sorted, not shuffled)
        int requiredDays = calculateRequiredDays(courses.size());
        List<String> selectedDays = selectDaysDeterministically(requiredDays, request.getDays());

        // Limit time slots to 5 per day (max capacity)
        List<String> limitedTimeSlots = request.getTimeSlots().subList(0, Math.min(5, request.getTimeSlots().size()));

        // 4. Build all possible time slots, sorted deterministically
        List<TimeSlot> allSlots = new ArrayList<>();
        for (String day : selectedDays) {
            for (String time : limitedTimeSlots) {
                for (String room : request.getRooms()) {
                    allSlots.add(new TimeSlot(day, time, room));
                }
            }
        }
        allSlots.sort(Comparator.comparing((TimeSlot s) -> s.day)
                .thenComparing(s -> s.time)
                .thenComparing(s -> s.room));

        // 5. Setup CSP Variables — each course gets the full domain (no round-robin restriction)
        List<CSPVariable> variables = new ArrayList<>();
        for (Course course : courses) {
            List<TimeSlot> domain = new ArrayList<>(allSlots);

            // Apply fixed room constraint if present
            if (request.getFixedRooms() != null && request.getFixedRooms().containsKey(course.getId())) {
                String fixedRoom = request.getFixedRooms().get(course.getId());
                domain.removeIf(slot -> !slot.room.equals(fixedRoom));
            }

            variables.add(new CSPVariable(course, domain));
        }

        // 6. Load existing schedules from OTHER years to check for global conflicts
        List<Schedule> existingSchedules = scheduleRepo.findBySemester(request.getSemester());

        // 7. Backtracking search with MRV heuristic
        Map<Long, TimeSlot> assignment = new HashMap<>();
        if (backtrackingSearch(variables, assignment, existingSchedules)) {
            // Save schedule in deterministic course-ID order
            List<Schedule> generatedSchedule = new ArrayList<>();
            for (Course c : courses) {
                TimeSlot slot = assignment.get(c.getId());
                String endTime = calculateEndTime(slot.time);
                Schedule s = new Schedule(c, slot.room, slot.day, slot.time, endTime, request.getSemester(), academicYear);
                generatedSchedule.add(s);
            }
            return scheduleRepo.saveAll(generatedSchedule);
        } else {
            throw diagnoseFailure(variables, existingSchedules);
        }
    }

    // Manual CRUD Operations
    public Schedule addManualSlot(Schedule s) {
        // Ensure Course is managed
        if (s.getCourse() != null && s.getCourse().getId() != null) {
            Course c = courseRepo.findById(s.getCourse().getId())
                    .orElseThrow(() -> new RuntimeException("Course with ID " + s.getCourse().getId() + " not found"));
            s.setCourse(c);
        } else {
             throw new IllegalArgumentException("Course ID is required");
        }

        // Validate conflicts
        if (hasConflict(s)) {
            throw new IllegalArgumentException("Conflict detected: This slot conflicts with an existing schedule.");
        }
        return scheduleRepo.save(s);
    }

    public Schedule updateManualSlot(Long id, Schedule updatedSchedule) {
        Schedule existing = scheduleRepo.findById(id).orElseThrow(() -> new RuntimeException("Schedule not found"));

        updatedSchedule.setSemester(existing.getSemester()); // Ensure consistency if needed

        // Check conflicts excluding the current slot
        if (hasConflictExcluding(updatedSchedule, id)) {
             throw new IllegalArgumentException("Conflict detected: This slot conflicts with an existing schedule.");
        }

        if (updatedSchedule.getCourse() != null && updatedSchedule.getCourse().getId() != null) {
             Course c = courseRepo.findById(updatedSchedule.getCourse().getId())
                 .orElseThrow(() -> new RuntimeException("Course not found"));
             existing.setCourse(c);
        }

        existing.setDayOfWeek(updatedSchedule.getDayOfWeek());
        existing.setRoom(updatedSchedule.getRoom());
        existing.setStartTime(updatedSchedule.getStartTime());
        existing.setEndTime(updatedSchedule.getEndTime());
        existing.setAcademicYear(updatedSchedule.getAcademicYear());

        return scheduleRepo.save(existing);
    }

    public void deleteSlot(Long id) {
        scheduleRepo.deleteById(id);
    }

    // =============== CSP SOLVER ===============

    private boolean backtrackingSearch(List<CSPVariable> variables, Map<Long, TimeSlot> assignment, List<Schedule> existingSchedules) {
        if (assignment.size() == variables.size()) {
            return true;
        }

        // MRV heuristic: pick the unassigned variable with the fewest consistent domain values
        CSPVariable var = selectUnassignedVariable(variables, assignment, existingSchedules);
        if (var == null) return true;

        for (TimeSlot value : var.domain) {
            if (isConsistent(var, value, assignment, variables, existingSchedules)) {
                assignment.put(var.course.getId(), value);
                if (backtrackingSearch(variables, assignment, existingSchedules)) {
                    return true;
                }
                assignment.remove(var.course.getId());
            }
        }
        return false;
    }

    private CSPVariable selectUnassignedVariable(List<CSPVariable> variables, Map<Long, TimeSlot> assignment, List<Schedule> existingSchedules) {
        CSPVariable best = null;
        int bestCount = Integer.MAX_VALUE;

        for (CSPVariable v : variables) {
            if (assignment.containsKey(v.course.getId())) continue;

            int count = 0;
            for (TimeSlot slot : v.domain) {
                if (isConsistent(v, slot, assignment, variables, existingSchedules)) {
                    count++;
                }
            }

            if (count < bestCount) {
                bestCount = count;
                best = v;
            }
        }
        return best;
    }

    private boolean isConsistent(CSPVariable var, TimeSlot value, Map<Long, TimeSlot> assignment, List<CSPVariable> allVars, List<Schedule> existingSchedules) {
        // 1. Check against currently building assignment (Internal Consistency)
        // IMPORTANT: All courses in 'allVars' are for the SAME academic year (same request)
        // So they CANNOT share the same day+time (students can't attend two classes at once)
        for (Map.Entry<Long, TimeSlot> entry : assignment.entrySet()) {
            Long assignedCourseId = entry.getKey();
            TimeSlot assignedSlot = entry.getValue();

            Course assignedCourse = allVars.stream()
                    .filter(v -> v.course.getId().equals(assignedCourseId))
                    .findFirst().map(v -> v.course).orElse(null);

            // Check for conflicts
            // For courses in the SAME academic year (same request), prohibit same day+time
            if (value.day.equals(assignedSlot.day) && value.time.equals(assignedSlot.time)) {
                // Same day and time - this is a conflict for same academic year
                return false;
            }

            // Also check traditional conflicts (room, instructor)
            if (isConflict(value, var.course, assignedSlot, assignedCourse)) {
                return false;
            }
        }

        // 2. Check against existing schedules in DB (Global Consistency across years/manual slots)
        // These are from OTHER academic years, so we only check room/instructor conflicts
        for (Schedule existing : existingSchedules) {
            // Convert existing schedule to TimeSlot format for comparison
            TimeSlot existingSlot = new TimeSlot(existing.getDayOfWeek(), existing.getStartTime(), existing.getRoom());
            // Reuse Check
            if (isConflict(value, var.course, existingSlot, existing.getCourse())) {
                return false;
            }
        }

        return true;
    }

    // New helper to perform the actual logic
    private boolean isConflict(TimeSlot slot1, Course course1, TimeSlot slot2, Course course2) {
         // Same Room, Same Time, Same Day - Room Conflict
         if (slot1.room.equals(slot2.room) &&
             slot1.day.equals(slot2.day) &&
             slot1.time.equals(slot2.time)) {
             return true;
         }

         // Instructor Conflict - Same instructor teaching two courses at the same time
         if (slot1.day.equals(slot2.day) && slot1.time.equals(slot2.time)) {
             if (course1.getDoctors() != null && course2.getDoctors() != null) {
                 // Check if any doctor is teaching both courses
                 boolean hasCommonDoctor = course1.getDoctors().stream()
                     .anyMatch(d1 -> course2.getDoctors().stream()
                         .anyMatch(d2 -> d1.getId().equals(d2.getId())));
                 if (hasCommonDoctor) {
                     return true;
                 }
             }
         }
         return false;
    }

    // =============== FAILURE DIAGNOSIS ===============

    private TimetableGenerationException diagnoseFailure(List<CSPVariable> variables, List<Schedule> existingSchedules) {
        // Run a greedy assignment (MRV-ordered) to identify which courses can't be placed and why
        Map<Long, TimeSlot> greedyAssignment = new HashMap<>();
        List<UnscheduledCourse> unscheduled = new ArrayList<>();

        // Sort by domain size (smallest first) for greedy
        List<CSPVariable> sorted = new ArrayList<>(variables);
        sorted.sort(Comparator.comparingInt(v -> v.domain.size()));

        for (CSPVariable var : sorted) {
            boolean placed = false;
            for (TimeSlot slot : var.domain) {
                if (isConsistent(var, slot, greedyAssignment, variables, existingSchedules)) {
                    greedyAssignment.put(var.course.getId(), slot);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                List<String> reasons = diagnoseSlotFailures(var, greedyAssignment, variables, existingSchedules);
                unscheduled.add(new UnscheduledCourse(var.course.getId(), var.course.getCourseCode(), reasons));
            }
        }

        // If greedy placed everything (backtracking failed due to ordering), report a general conflict
        if (unscheduled.isEmpty()) {
            List<String> reasons = List.of("Constraints are mutually unsatisfiable — no valid combination exists for all courses together");
            // Report the last variable (hardest to place) as the problematic one
            CSPVariable last = sorted.get(sorted.size() - 1);
            unscheduled.add(new UnscheduledCourse(last.course.getId(), last.course.getCourseCode(), reasons));
        }

        return new TimetableGenerationException(unscheduled, variables.size());
    }

    private List<String> diagnoseSlotFailures(CSPVariable var, Map<Long, TimeSlot> assignment, List<CSPVariable> allVars, List<Schedule> existingSchedules) {
        if (var.domain.isEmpty()) {
            return List.of("No available time slots (fixed room constraint may be too restrictive)");
        }

        Set<String> sameYearTimeBlockers = new TreeSet<>();
        Set<String> roomBlockers = new TreeSet<>();
        Set<String> instructorBlockers = new TreeSet<>();
        int externalRoomConflicts = 0;
        int externalInstructorConflicts = 0;

        for (TimeSlot slot : var.domain) {
            // Check against assigned courses in current request
            for (Map.Entry<Long, TimeSlot> entry : assignment.entrySet()) {
                TimeSlot assigned = entry.getValue();
                Course assignedCourse = allVars.stream()
                        .filter(v -> v.course.getId().equals(entry.getKey()))
                        .findFirst().map(v -> v.course).orElse(null);
                if (assignedCourse == null) continue;

                if (slot.day.equals(assigned.day) && slot.time.equals(assigned.time)) {
                    sameYearTimeBlockers.add(assignedCourse.getCourseCode());
                    if (slot.room.equals(assigned.room)) {
                        roomBlockers.add(assignedCourse.getCourseCode());
                    }
                    if (var.course.getDoctors() != null && assignedCourse.getDoctors() != null) {
                        boolean shared = var.course.getDoctors().stream()
                                .anyMatch(d1 -> assignedCourse.getDoctors().stream()
                                        .anyMatch(d2 -> d1.getId().equals(d2.getId())));
                        if (shared) {
                            instructorBlockers.add(assignedCourse.getCourseCode());
                        }
                    }
                }
            }
            // Check against existing DB schedules (other years)
            for (Schedule existing : existingSchedules) {
                TimeSlot existingSlot = new TimeSlot(existing.getDayOfWeek(), existing.getStartTime(), existing.getRoom());
                if (slot.day.equals(existingSlot.day) && slot.time.equals(existingSlot.time)) {
                    if (slot.room.equals(existingSlot.room)) {
                        externalRoomConflicts++;
                    }
                    if (var.course.getDoctors() != null && existing.getCourse().getDoctors() != null) {
                        boolean shared = var.course.getDoctors().stream()
                                .anyMatch(d1 -> existing.getCourse().getDoctors().stream()
                                        .anyMatch(d2 -> d1.getId().equals(d2.getId())));
                        if (shared) {
                            externalInstructorConflicts++;
                        }
                    }
                }
            }
        }

        List<String> reasons = new ArrayList<>();
        if (!sameYearTimeBlockers.isEmpty()) {
            reasons.add("All available time slots conflict with same-year courses: " + sameYearTimeBlockers);
        }
        if (!instructorBlockers.isEmpty()) {
            reasons.add("Instructor shared with courses already scheduled at those times: " + instructorBlockers);
        }
        if (!roomBlockers.isEmpty()) {
            reasons.add("Room conflicts with: " + roomBlockers);
        }
        if (externalRoomConflicts > 0) {
            reasons.add(externalRoomConflicts + " slot(s) blocked by room conflicts with other-year schedules");
        }
        if (externalInstructorConflicts > 0) {
            reasons.add(externalInstructorConflicts + " slot(s) blocked by instructor conflicts with other-year schedules");
        }
        if (reasons.isEmpty()) {
            reasons.add("No feasible slot — domain exhausted by combined constraints (" + var.domain.size() + " candidates tried)");
        }
        return reasons;
    }

    // =============== CONFLICT CHECKS FOR MANUAL CRUD ===============

    private boolean hasConflict(Schedule s) {
        // Check against all schedules in semester
        List<Schedule> others = scheduleRepo.findBySemester(s.getSemester());
        TimeSlot newSlot = new TimeSlot(s.getDayOfWeek(), s.getStartTime(), s.getRoom());

        for (Schedule other : others) {
            TimeSlot otherSlot = new TimeSlot(other.getDayOfWeek(), other.getStartTime(), other.getRoom());
            if (isConflict(newSlot, s.getCourse(), otherSlot, other.getCourse())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasConflictExcluding(Schedule s, Long excludeId) {
        List<Schedule> others = scheduleRepo.findBySemester(s.getSemester());
        TimeSlot newSlot = new TimeSlot(s.getDayOfWeek(), s.getStartTime(), s.getRoom());

        for (Schedule other : others) {
            if (other.getId().equals(excludeId)) continue;

            TimeSlot otherSlot = new TimeSlot(other.getDayOfWeek(), other.getStartTime(), other.getRoom());
            if (isConflict(newSlot, s.getCourse(), otherSlot, other.getCourse())) {
                return true;
            }
        }
        return false;
    }

    // =============== HELPERS ===============

    private String calculateEndTime(String startTime) {
        try {
            String[] parts = startTime.split(":");
            int hour = Integer.parseInt(parts[0]);
            int nextHour = hour + 1;
            return String.format("%02d:%s", nextHour, parts[1]);
        } catch (Exception e) {
            return startTime;
        }
    }

    /**
     * Calculate required days based on course count for optimal distribution.
     * 1-4 courses = 1 day, 5-8 = 2, 9-12 = 3, 13-16 = 4, 17+ = 5 (max).
     */
    private int calculateRequiredDays(int courseCount) {
        if (courseCount <= 4) return 1;
        if (courseCount <= 8) return 2;
        if (courseCount <= 12) return 3;
        if (courseCount <= 16) return 4;
        return 5; // Maximum 5 days
    }

    /**
     * Select N days deterministically: sort the available days and take the first N.
     * This replaces the old random-shuffle approach to ensure reproducible results.
     */
    private List<String> selectDaysDeterministically(int requiredDays, List<String> availableDays) {
        List<String> sorted = new ArrayList<>(availableDays);
        Collections.sort(sorted);
        int actualDays = Math.min(requiredDays, sorted.size());
        return new ArrayList<>(sorted.subList(0, actualDays));
    }

    // =============== INNER TYPES ===============

    static class CSPVariable {
        Course course;
        List<TimeSlot> domain;

        public CSPVariable(Course course, List<TimeSlot> domain) {
            this.course = course;
            this.domain = domain;
        }
    }

    static class TimeSlot {
        String day;
        String time;
        String room;

        public TimeSlot(String day, String time, String room) {
            this.day = day;
            this.time = time;
            this.room = room;
        }
    }
}
