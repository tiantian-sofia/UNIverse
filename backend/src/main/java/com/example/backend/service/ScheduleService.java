package com.example.backend.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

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

        // 3. Deterministic seed — same inputs always produce the same schedule
        long seed = computeDeterministicSeed(request);
        Random rng = new Random(seed);

        // 4. Sort available days deterministically, then shuffle with seeded RNG
        List<String> sortedDays = new ArrayList<>(request.getDays());
        Collections.sort(sortedDays);
        List<String> shuffledDays = new ArrayList<>(sortedDays);
        Collections.shuffle(shuffledDays, rng);

        // Sort time slots and rooms for deterministic domain ordering
        List<String> sortedTimeSlots = new ArrayList<>(request.getTimeSlots());
        Collections.sort(sortedTimeSlots);
        List<String> sortedRooms = new ArrayList<>(request.getRooms());
        Collections.sort(sortedRooms);

        // 5. Build full domain — every (day, time, room) combination
        List<TimeSlot> fullDomain = new ArrayList<>();
        for (String day : shuffledDays) {
            for (String time : sortedTimeSlots) {
                for (String room : sortedRooms) {
                    fullDomain.add(new TimeSlot(day, time, room));
                }
            }
        }

        // 6. Setup CSP variables — all courses share the same full domain
        List<CSPVariable> variables = new ArrayList<>();
        for (Course course : courses) {
            List<TimeSlot> domain = new ArrayList<>(fullDomain);

            // Apply fixed-room constraint if present
            if (request.getFixedRooms() != null && request.getFixedRooms().containsKey(course.getId())) {
                String fixedRoom = request.getFixedRooms().get(course.getId());
                domain.removeIf(slot -> !slot.room.equals(fixedRoom));
            }

            variables.add(new CSPVariable(course, domain));
        }

        // 7. Load existing schedules from OTHER academic years for global conflict checking
        List<Schedule> existingSchedules = scheduleRepo.findBySemester(request.getSemester());

        // 8. Backtracking search with MRV heuristic
        Map<Long, TimeSlot> assignment = new HashMap<>();
        Map<Long, TimeSlot> bestAssignmentRef[] = new Map[]{ new HashMap<>() };

        if (backtrackingSearch(variables, assignment, existingSchedules, bestAssignmentRef)) {
            // Success — build Schedule entities
            List<Schedule> generatedSchedule = new ArrayList<>();
            for (Map.Entry<Long, TimeSlot> entry : assignment.entrySet()) {
                Course c = courses.stream()
                        .filter(x -> x.getId().equals(entry.getKey()))
                        .findFirst().orElseThrow();
                TimeSlot slot = entry.getValue();
                String endTime = calculateEndTime(slot.time);
                Schedule s = new Schedule(c, slot.room, slot.day, slot.time, endTime,
                        request.getSemester(), academicYear);
                generatedSchedule.add(s);
            }
            return scheduleRepo.saveAll(generatedSchedule);
        } else {
            // Failure — analyze and throw structured error
            throw analyzeFailure(variables, bestAssignmentRef[0], existingSchedules);
        }
    }

    // ====================== MANUAL CRUD OPERATIONS ======================

    public Schedule addManualSlot(Schedule s) {
        if (s.getCourse() != null && s.getCourse().getId() != null) {
            Course c = courseRepo.findById(s.getCourse().getId())
                    .orElseThrow(() -> new RuntimeException("Course with ID " + s.getCourse().getId() + " not found"));
            s.setCourse(c);
        } else {
             throw new IllegalArgumentException("Course ID is required");
        }

        if (hasConflict(s)) {
            throw new IllegalArgumentException("Conflict detected: This slot conflicts with an existing schedule.");
        }
        return scheduleRepo.save(s);
    }

    public Schedule updateManualSlot(Long id, Schedule updatedSchedule) {
        Schedule existing = scheduleRepo.findById(id).orElseThrow(() -> new RuntimeException("Schedule not found"));

        updatedSchedule.setSemester(existing.getSemester());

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

    // ====================== CSP BACKTRACKING SOLVER ======================

    @SuppressWarnings("unchecked")
    private boolean backtrackingSearch(List<CSPVariable> variables, Map<Long, TimeSlot> assignment,
                                       List<Schedule> existingSchedules,
                                       Map<Long, TimeSlot> bestAssignmentRef[]) {
        // Base case: all variables assigned
        if (assignment.size() == variables.size()) {
            return true;
        }

        // Track best partial assignment for failure analysis
        if (assignment.size() > bestAssignmentRef[0].size()) {
            bestAssignmentRef[0] = new HashMap<>(assignment);
        }

        // MRV (Minimum Remaining Values) heuristic — pick the most constrained variable first.
        // Ties broken by insertion order (deterministic since variable list is built in course-ID order).
        CSPVariable var = null;
        int minConsistent = Integer.MAX_VALUE;

        for (CSPVariable v : variables) {
            if (!assignment.containsKey(v.course.getId())) {
                int consistentCount = 0;
                for (TimeSlot value : v.domain) {
                    if (isConsistent(v, value, assignment, variables, existingSchedules)) {
                        consistentCount++;
                    }
                }
                if (consistentCount < minConsistent) {
                    minConsistent = consistentCount;
                    var = v;
                }
            }
        }

        if (var == null) return true;

        // Early termination: if the most constrained variable has zero consistent values, prune now
        if (minConsistent == 0) {
            return false;
        }

        // Try each value in the deterministic domain order
        for (TimeSlot value : var.domain) {
            if (isConsistent(var, value, assignment, variables, existingSchedules)) {
                assignment.put(var.course.getId(), value);
                if (backtrackingSearch(variables, assignment, existingSchedules, bestAssignmentRef)) {
                    return true;
                }
                assignment.remove(var.course.getId());
            }
        }
        return false;
    }

    private boolean isConsistent(CSPVariable var, TimeSlot value, Map<Long, TimeSlot> assignment,
                                 List<CSPVariable> allVars, List<Schedule> existingSchedules) {
        // 1. Check against currently building assignment (same request / same academic year)
        for (Map.Entry<Long, TimeSlot> entry : assignment.entrySet()) {
            Long assignedCourseId = entry.getKey();
            TimeSlot assignedSlot = entry.getValue();

            Course assignedCourse = allVars.stream()
                    .filter(v -> v.course.getId().equals(assignedCourseId))
                    .findFirst().map(v -> v.course).orElse(null);

            // Same day+time → student time conflict (students take all courses in the request)
            if (value.day.equals(assignedSlot.day) && value.time.equals(assignedSlot.time)) {
                return false;
            }

            // Room / instructor conflict
            if (isConflict(value, var.course, assignedSlot, assignedCourse)) {
                return false;
            }
        }

        // 2. Check against existing schedules in DB (other academic years / manual slots)
        for (Schedule existing : existingSchedules) {
            TimeSlot existingSlot = new TimeSlot(existing.getDayOfWeek(), existing.getStartTime(), existing.getRoom());
            if (isConflict(value, var.course, existingSlot, existing.getCourse())) {
                return false;
            }
        }

        return true;
    }

    private boolean isConflict(TimeSlot slot1, Course course1, TimeSlot slot2, Course course2) {
         // Room conflict — same room, same day, same time
         if (slot1.room.equals(slot2.room) &&
             slot1.day.equals(slot2.day) &&
             slot1.time.equals(slot2.time)) {
             return true;
         }

         // Instructor conflict — same instructor teaching two courses at the same day+time
         if (slot1.day.equals(slot2.day) && slot1.time.equals(slot2.time)) {
             if (course1.getDoctors() != null && course2.getDoctors() != null) {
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

    private boolean hasConflict(Schedule s) {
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

    // ====================== FAILURE ANALYSIS ======================

    private TimetableException analyzeFailure(List<CSPVariable> variables,
                                               Map<Long, TimeSlot> bestAssignment,
                                               List<Schedule> existingSchedules) {
        TimetableException.Builder builder = TimetableException.builder();

        // Record successfully scheduled courses
        for (Map.Entry<Long, TimeSlot> entry : bestAssignment.entrySet()) {
            Course c = findCourseById(variables, entry.getKey());
            if (c != null) {
                builder.addScheduledCourse(c.getCourseCode());
            }
        }

        // Analyze each unassigned course
        for (CSPVariable var : variables) {
            if (!bestAssignment.containsKey(var.course.getId())) {
                List<TimetableException.ConstraintInfo> constraints = new ArrayList<>();

                for (TimeSlot slot : var.domain) {
                    analyzeSlotBlocking(var, slot, variables, bestAssignment,
                            existingSchedules, constraints);
                }

                builder.addFailedCourse(new TimetableException.CourseFailure(
                        var.course.getCourseCode(),
                        var.course.getName(),
                        constraints));
            }
        }

        return builder.build();
    }

    /**
     * For a given unplaced course and candidate slot, determine the MOST SPECIFIC
     * constraint that blocks it and append to {@code constraints}.
     *
     * Priority: room > instructor > student-time > existing-schedule.
     * When a slot shares the same (day, time) with an assigned course, both
     * student-time and (possibly) room/instructor constraints fire — we report the
     * more specific one so the caller gets actionable information.
     */
    private void analyzeSlotBlocking(CSPVariable var, TimeSlot slot,
                                     List<CSPVariable> variables,
                                     Map<Long, TimeSlot> bestAssignment,
                                     List<Schedule> existingSchedules,
                                     List<TimetableException.ConstraintInfo> constraints) {
        // Check against best-assignment entries (most specific reason first)
        for (Map.Entry<Long, TimeSlot> assigned : bestAssignment.entrySet()) {
            TimeSlot aSlot = assigned.getValue();
            Course assignedCourse = findCourseById(variables, assigned.getKey());
            String code = assignedCourse != null ? assignedCourse.getCourseCode() : null;

            // 1) Room conflict — same room + day + time
            if (slot.room.equals(aSlot.room)
                    && slot.day.equals(aSlot.day)
                    && slot.time.equals(aSlot.time)) {
                constraints.add(new TimetableException.ConstraintInfo(
                        slotToString(slot),
                        TimetableException.ConstraintType.ROOM_CONFLICT, code, null));
                return;
            }

            // 2) Instructor conflict — shared instructor + same day + time
            if (slot.day.equals(aSlot.day) && slot.time.equals(aSlot.time)
                    && assignedCourse != null
                    && hasSharedInstructor(var.course, assignedCourse)) {
                constraints.add(new TimetableException.ConstraintInfo(
                        slotToString(slot),
                        TimetableException.ConstraintType.INSTRUCTOR_CONFLICT, code, null));
                return;
            }

            // 3) Student time conflict — same day + time (generic)
            if (slot.day.equals(aSlot.day) && slot.time.equals(aSlot.time)) {
                constraints.add(new TimetableException.ConstraintInfo(
                        slotToString(slot),
                        TimetableException.ConstraintType.STUDENT_TIME_CONFLICT, code, null));
                return;
            }
        }

        // Check existing DB schedules
        for (Schedule existing : existingSchedules) {
            TimeSlot eSlot = new TimeSlot(
                    existing.getDayOfWeek(), existing.getStartTime(), existing.getRoom());
            if (isConflict(slot, var.course, eSlot, existing.getCourse())) {
                constraints.add(new TimetableException.ConstraintInfo(
                        slotToString(slot),
                        TimetableException.ConstraintType.EXISTING_SCHEDULE_CONFLICT,
                        existing.getCourse() != null ? existing.getCourse().getCourseCode() : null,
                        "existing schedule in " + existing.getAcademicYear()));
                return;
            }
        }
    }

    private boolean hasSharedInstructor(Course c1, Course c2) {
        if (c1.getDoctors() == null || c2.getDoctors() == null) return false;
        return c1.getDoctors().stream()
                .anyMatch(d1 -> c2.getDoctors().stream()
                        .anyMatch(d2 -> d1.getId().equals(d2.getId())));
    }

    private Course findCourseById(List<CSPVariable> variables, Long courseId) {
        return variables.stream()
                .filter(v -> v.course.getId().equals(courseId))
                .findFirst()
                .map(v -> v.course)
                .orElse(null);
    }

    private String slotToString(TimeSlot slot) {
        return slot.day + " " + slot.time + " " + slot.room;
    }

    // ====================== HELPERS ======================

    /**
     * Compute a deterministic seed from the request contents so that identical
     * inputs always produce the same timetable.
     */
    private long computeDeterministicSeed(TimetableRequest request) {
        long hash = 17;
        if (request.getCourseIds() != null) {
            for (Long id : request.getCourseIds()) {
                hash = hash * 31 + (id != null ? id : 0);
            }
        }
        hash = hash * 31 + (request.getSemester() != null ? request.getSemester().hashCode() : 0);
        hash = hash * 31 + (request.getAcademicYear() != null ? request.getAcademicYear().hashCode() : 0);
        return hash;
    }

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

    // ====================== INNER CLASSES ======================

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
        String time;
        String room;

        public TimeSlot(String day, String time, String room) {
            this.day = day;
            this.time = time;
            this.room = room;
        }
    }
}
