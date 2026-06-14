package com.example.backend.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.example.backend.dto.request.TimetableRequest;
import com.example.backend.entity.Course;
import com.example.backend.entity.Schedule;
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

        // 2. Fetch all courses
        List<Course> courses = courseRepo.findAllById(request.getCourseIds());
        System.out.println("[TIMETABLE GEN] Requested course IDs: " + request.getCourseIds());
        System.out.println("[TIMETABLE GEN] Found " + courses.size() + " courses in DB");
        for (Course c : courses) {
            System.out.println("  - Course: " + c.getCourseCode() + " (ID: " + c.getId() + "), Duration: " + c.getDurationMinutes() + "min, Doctors: " + c.getDoctors().size());
        }

        // 3. SMART DAY DISTRIBUTION
        int requiredDays = calculateRequiredDays(courses.size());
        System.out.println("[SMART SCHEDULING] Course count: " + courses.size() + " → Required days: " + requiredDays);

        List<String> selectedDays = selectRandomDays(requiredDays, request.getDays());
        System.out.println("[SMART SCHEDULING] Selected days (random): " + selectedDays);

        // Limit time slots to 5 per day (max capacity)
        List<String> limitedTimeSlots = request.getTimeSlots().subList(0, Math.min(5, request.getTimeSlots().size()));
        System.out.println("[SMART SCHEDULING] Time slots limited to " + limitedTimeSlots.size() + ": " + limitedTimeSlots);

        // Compute the latest possible end time (last slot + 1 hour as boundary)
        int latestEndMinutes = 0;
        for (String ts : limitedTimeSlots) {
            int m = toMinutes(ts) + 60;
            if (m > latestEndMinutes) latestEndMinutes = m;
        }

        // 4. Setup CSP Variables and Domains
        List<CSPVariable> variables = new ArrayList<>();

        // ROUND-ROBIN DAY ASSIGNMENT for even distribution
        System.out.println("[ROUND-ROBIN] Assigning courses to days evenly...");
        int courseIndex = 0;
        for (Course course : courses) {
            int dayIndex = courseIndex % selectedDays.size();
            String assignedDay = selectedDays.get(dayIndex);
            int duration = course.getDurationMinutes() != null ? course.getDurationMinutes() : 60;

            System.out.println("  - Course " + course.getCourseCode() + " → " + assignedDay + " (duration: " + duration + "min, round-robin " + (courseIndex + 1) + ")");

            // Create domain with ONLY the assigned day, filtering slots where course fits within boundary
            List<TimeSlot> variableDomain = new ArrayList<>();
            for (String time : limitedTimeSlots) {
                String endTime = calculateEndTime(time, duration);
                // Only include slot if the course end time doesn't exceed the schedule boundary
                if (toMinutes(endTime) <= latestEndMinutes) {
                    for (String room : request.getRooms()) {
                        variableDomain.add(new TimeSlot(assignedDay, time, endTime, room));
                    }
                }
            }

            // Apply Room Constraint if present
            if (request.getFixedRooms() != null && request.getFixedRooms().containsKey(course.getId())) {
                String fixedRoom = request.getFixedRooms().get(course.getId());
                variableDomain.removeIf(slot -> !slot.room.equals(fixedRoom));
                System.out.println("    → Fixed to room " + fixedRoom + ", domain size: " + variableDomain.size());
            } else {
                System.out.println("    → Domain size: " + variableDomain.size());
            }

            variables.add(new CSPVariable(course, variableDomain));
            courseIndex++;
        }

        // 5. Load existing schedules from OTHER years to check for global conflicts
        List<Schedule> existingSchedules = scheduleRepo.findBySemester(request.getSemester());
        System.out.println("[TIMETABLE GEN] Found " + existingSchedules.size() + " existing schedules for semester " + request.getSemester());

        // 6. Backtracking Search with MRV + Forward Checking
        Map<Long, TimeSlot> assignment = new HashMap<>();
        System.out.println("[TIMETABLE GEN] Starting backtracking search (MRV + Forward Checking) for " + variables.size() + " courses...");
        if (backtrackingSearch(variables, assignment, existingSchedules)) {
            System.out.println("[TIMETABLE GEN] SUCCESS! Generated schedule for " + assignment.size() + " courses");
            // Save Schedule
            List<Schedule> generatedSchedule = new ArrayList<>();
            for (Map.Entry<Long, TimeSlot> entry : assignment.entrySet()) {
                Course c = courses.stream().filter(x -> x.getId().equals(entry.getKey())).findFirst().orElseThrow();
                TimeSlot slot = entry.getValue();

                Schedule s = new Schedule(c, slot.room, slot.day, slot.time, slot.endTime, request.getSemester(), academicYear);
                generatedSchedule.add(s);
                System.out.println("  - Scheduled: " + c.getCourseCode() + " on " + slot.day + " at " + slot.time + "-" + slot.endTime + " in " + slot.room);
            }
            return scheduleRepo.saveAll(generatedSchedule);
        } else {
            System.out.println("[TIMETABLE GEN] FAILED! Could only assign " + assignment.size() + " out of " + variables.size() + " courses");
            throw new RuntimeException("Could not generate a valid timetable with given constraints.");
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

        // Auto-calculate endTime from course duration if not provided
        if (s.getEndTime() == null || s.getEndTime().isEmpty()) {
            int duration = s.getCourse().getDurationMinutes() != null ? s.getCourse().getDurationMinutes() : 60;
            s.setEndTime(calculateEndTime(s.getStartTime(), duration));
        }

        // Validate conflicts
        if (hasConflict(s)) {
            throw new IllegalArgumentException("Conflict detected: This slot conflicts with an existing schedule.");
        }
        return scheduleRepo.save(s);
    }

    public Schedule updateManualSlot(Long id, Schedule updatedSchedule) {
        Schedule existing = scheduleRepo.findById(id).orElseThrow(() -> new RuntimeException("Schedule not found"));

        updatedSchedule.setSemester(existing.getSemester());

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

    // =============== CSP SOLVER WITH MRV + FORWARD CHECKING ===============

    private boolean backtrackingSearch(List<CSPVariable> variables, Map<Long, TimeSlot> assignment, List<Schedule> existingSchedules) {
        if (assignment.size() == variables.size()) {
            return true;
        }

        // MRV: select the unassigned variable with the fewest remaining domain values
        CSPVariable var = variables.stream()
                .filter(v -> !assignment.containsKey(v.course.getId()))
                .min(Comparator.comparingInt(v -> v.domain.size()))
                .orElse(null);

        if (var == null) return true;

        for (TimeSlot value : new ArrayList<>(var.domain)) {
            if (isConsistent(var, value, assignment, variables, existingSchedules)) {
                assignment.put(var.course.getId(), value);

                // Forward Checking: prune domains of unassigned variables
                Map<Long, List<TimeSlot>> savedDomains = new HashMap<>();
                boolean domainWipedOut = false;

                for (CSPVariable other : variables) {
                    if (assignment.containsKey(other.course.getId())) continue;
                    // Save current domain before pruning
                    savedDomains.put(other.course.getId(), new ArrayList<>(other.domain));
                    // Remove values inconsistent with the new assignment
                    other.domain.removeIf(slot ->
                        !isConsistentPair(other, slot, var, value, existingSchedules)
                    );
                    if (other.domain.isEmpty()) {
                        domainWipedOut = true;
                        break;
                    }
                }

                if (!domainWipedOut && backtrackingSearch(variables, assignment, existingSchedules)) {
                    return true;
                }

                // Backtrack: restore pruned domains
                for (CSPVariable other : variables) {
                    if (savedDomains.containsKey(other.course.getId())) {
                        other.domain = savedDomains.get(other.course.getId());
                    }
                }
                assignment.remove(var.course.getId());
            }
        }
        return false;
    }

    /**
     * Check if assigning 'value' to 'var' is consistent with all current assignments and existing schedules.
     */
    private boolean isConsistent(CSPVariable var, TimeSlot value, Map<Long, TimeSlot> assignment, List<CSPVariable> allVars, List<Schedule> existingSchedules) {
        // 1. Check against currently building assignment (Internal Consistency)
        for (Map.Entry<Long, TimeSlot> entry : assignment.entrySet()) {
            Long assignedCourseId = entry.getKey();
            TimeSlot assignedSlot = entry.getValue();

            Course assignedCourse = allVars.stream()
                    .filter(v -> v.course.getId().equals(assignedCourseId))
                    .findFirst().map(v -> v.course).orElse(null);

            // For courses in the SAME academic year: no time overlap on the same day
            if (value.day.equals(assignedSlot.day) && timesOverlap(value.time, value.endTime, assignedSlot.time, assignedSlot.endTime)) {
                return false;
            }

            // Also check room and instructor conflicts
            if (isConflict(value, var.course, assignedSlot, assignedCourse)) {
                return false;
            }
        }

        // 2. Check against existing schedules in DB (Global Consistency across years/manual slots)
        for (Schedule existing : existingSchedules) {
            TimeSlot existingSlot = new TimeSlot(existing.getDayOfWeek(), existing.getStartTime(), existing.getEndTime(), existing.getRoom());
            if (isConflict(value, var.course, existingSlot, existing.getCourse())) {
                return false;
            }
        }

        return true;
    }

    /**
     * Forward checking helper: check if 'candidateSlot' for 'candidateVar' is consistent
     * with the single new assignment of 'assignedValue' to 'assignedVar'.
     */
    private boolean isConsistentPair(CSPVariable candidateVar, TimeSlot candidateSlot, CSPVariable assignedVar, TimeSlot assignedValue, List<Schedule> existingSchedules) {
        // Same academic year: no time overlap on the same day
        if (candidateSlot.day.equals(assignedValue.day) && timesOverlap(candidateSlot.time, candidateSlot.endTime, assignedValue.time, assignedValue.endTime)) {
            return false;
        }
        // Room and instructor conflict
        if (isConflict(candidateSlot, candidateVar.course, assignedValue, assignedVar.course)) {
            return false;
        }
        return true;
    }

    // =============== CONFLICT DETECTION WITH TIME OVERLAP ===============

    /**
     * Check if two time slots conflict (room double-booking or instructor double-booking).
     * Uses time-range overlap instead of exact start-time equality.
     */
    private boolean isConflict(TimeSlot slot1, Course course1, TimeSlot slot2, Course course2) {
        if (!slot1.day.equals(slot2.day)) {
            return false;
        }

        boolean overlap = timesOverlap(slot1.time, slot1.endTime, slot2.time, slot2.endTime);
        if (!overlap) {
            return false;
        }

        // Same Room + overlapping time = Room Conflict
        if (slot1.room.equals(slot2.room)) {
            return true;
        }

        // Overlapping time + shared instructor = Instructor Conflict
        if (course1 != null && course2 != null && course1.getDoctors() != null && course2.getDoctors() != null) {
            boolean hasCommonDoctor = course1.getDoctors().stream()
                .anyMatch(d1 -> course2.getDoctors().stream()
                    .anyMatch(d2 -> d1.getId().equals(d2.getId())));
            if (hasCommonDoctor) {
                return true;
            }
        }

        return false;
    }

    private boolean hasConflict(Schedule s) {
        List<Schedule> others = scheduleRepo.findBySemester(s.getSemester());
        TimeSlot newSlot = new TimeSlot(s.getDayOfWeek(), s.getStartTime(), s.getEndTime(), s.getRoom());

        for (Schedule other : others) {
            TimeSlot otherSlot = new TimeSlot(other.getDayOfWeek(), other.getStartTime(), other.getEndTime(), other.getRoom());
            if (isConflict(newSlot, s.getCourse(), otherSlot, other.getCourse())) {
                return true;
            }
        }
        return false;
    }

    private boolean hasConflictExcluding(Schedule s, Long excludeId) {
        List<Schedule> others = scheduleRepo.findBySemester(s.getSemester());
        TimeSlot newSlot = new TimeSlot(s.getDayOfWeek(), s.getStartTime(), s.getEndTime(), s.getRoom());

        for (Schedule other : others) {
            if (other.getId().equals(excludeId)) continue;

            TimeSlot otherSlot = new TimeSlot(other.getDayOfWeek(), other.getStartTime(), other.getEndTime(), other.getRoom());
            if (isConflict(newSlot, s.getCourse(), otherSlot, other.getCourse())) {
                return true;
            }
        }
        return false;
    }

    // =============== TIME HELPERS ===============

    /**
     * Parse "HH:mm" to minutes since midnight.
     */
    private int toMinutes(String time) {
        String[] parts = time.split(":");
        return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
    }

    /**
     * Check whether two time ranges overlap.
     * Two ranges [s1, e1) and [s2, e2) overlap iff s1 < e2 AND s2 < e1.
     */
    private boolean timesOverlap(String start1, String end1, String start2, String end2) {
        return toMinutes(start1) < toMinutes(end2) && toMinutes(start2) < toMinutes(end1);
    }

    /**
     * Calculate end time from start time and duration in minutes.
     */
    private String calculateEndTime(String startTime, int durationMinutes) {
        int totalMinutes = toMinutes(startTime) + durationMinutes;
        return String.format("%02d:%02d", totalMinutes / 60, totalMinutes % 60);
    }

    // =============== SMART DAY DISTRIBUTION HELPERS ===============

    private int calculateRequiredDays(int courseCount) {
        if (courseCount <= 4) return 1;
        if (courseCount <= 8) return 2;
        if (courseCount <= 12) return 3;
        if (courseCount <= 16) return 4;
        return 5;
    }

    private List<String> selectRandomDays(int requiredDays, List<String> availableDays) {
        List<String> shuffled = new ArrayList<>(availableDays);
        Collections.shuffle(shuffled);
        int actualDays = Math.min(requiredDays, shuffled.size());
        return shuffled.subList(0, actualDays);
    }

    // =============== INNER CLASSES ===============

    private static class CSPVariable {
        Course course;
        List<TimeSlot> domain;

        public CSPVariable(Course course, List<TimeSlot> domain) {
            this.course = course;
            this.domain = domain;
        }
    }

    private static class TimeSlot {
        String day;
        String time;      // start time "HH:mm"
        String endTime;   // end time "HH:mm"
        String room;

        public TimeSlot(String day, String time, String endTime, String room) {
            this.day = day;
            this.time = time;
            this.endTime = endTime;
            this.room = room;
        }
    }
}
