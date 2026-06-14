package com.example.backend.service;

import java.util.ArrayList;
import java.util.Collections;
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
            System.out.println("  - Course: " + c.getCourseCode() + " (ID: " + c.getId() + "), Doctors: " + c.getDoctors().size() + ", Duration: " + c.getDurationHours() + "h");
        }

        // 3. SMART DAY DISTRIBUTION
        int requiredDays = calculateRequiredDays(courses.size());
        System.out.println("[SMART SCHEDULING] Course count: " + courses.size() + " -> Required days: " + requiredDays);

        List<String> selectedDays = selectRandomDays(requiredDays, request.getDays());
        System.out.println("[SMART SCHEDULING] Selected days (random): " + selectedDays);

        // Limit time slots to 5 per day (max capacity)
        List<String> limitedTimeSlots = request.getTimeSlots().subList(0, Math.min(5, request.getTimeSlots().size()));
        System.out.println("[SMART SCHEDULING] Time slots limited to " + limitedTimeSlots.size() + ": " + limitedTimeSlots);

        // 4. Setup CSP Variables and Domains
        List<CSPVariable> variables = new ArrayList<>();
        List<TimeSlot> allSlots = new ArrayList<>();

        // Create all possible slots (Day + Time + Room) using SELECTED days and LIMITED time slots
        for (String day : selectedDays) {
            for (String time : limitedTimeSlots) {
                for (String room : request.getRooms()) {
                    allSlots.add(new TimeSlot(day, time, room));
                }
            }
        }
        System.out.println("[TIMETABLE GEN] Created " + allSlots.size() + " total time slots");
        System.out.println("  Selected Days: " + selectedDays);
        System.out.println("  Limited Times: " + limitedTimeSlots);
        System.out.println("  Rooms: " + request.getRooms());

        // ROUND-ROBIN DAY ASSIGNMENT for even distribution
        System.out.println("[ROUND-ROBIN] Assigning courses to days evenly...");
        int courseIndex = 0;
        for (Course course : courses) {
            int dayIndex = courseIndex % selectedDays.size();
            String assignedDay = selectedDays.get(dayIndex);

            double duration = (course.getDurationHours() != null) ? course.getDurationHours() : 1.0;

            System.out.println("  - Course " + course.getCourseCode() + " -> " + assignedDay
                    + " (round-robin " + (courseIndex + 1) + "), duration: " + duration + "h");

            // Create domain with ONLY the assigned day (forcing round-robin distribution)
            List<TimeSlot> variableDomain = new ArrayList<>();
            for (String time : limitedTimeSlots) {
                for (String room : request.getRooms()) {
                    variableDomain.add(new TimeSlot(assignedDay, time, room, duration));
                }
            }

            // Apply Room Constraint if present
            if (request.getFixedRooms() != null && request.getFixedRooms().containsKey(course.getId())) {
                String fixedRoom = request.getFixedRooms().get(course.getId());
                variableDomain.removeIf(slot -> !slot.room.equals(fixedRoom));
                System.out.println("    -> Fixed to room " + fixedRoom + ", domain size: " + variableDomain.size());
            } else {
                System.out.println("    -> Domain size: " + variableDomain.size());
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

                String endTime = calculateEndTime(slot.time, slot.duration);

                Schedule s = new Schedule(c, slot.room, slot.day, slot.time, endTime, request.getSemester(), academicYear);
                generatedSchedule.add(s);
                System.out.println("  - Scheduled: " + c.getCourseCode() + " on " + slot.day + " at " + slot.time + "-" + endTime + " in " + slot.room);
            }
            return scheduleRepo.saveAll(generatedSchedule);
        } else {
            System.out.println("[TIMETABLE GEN] FAILED! Could only assign " + assignment.size() + " out of " + variables.size() + " courses");
            throw new RuntimeException("Could not generate a valid timetable with given constraints.");
        }
    }

    // ====================== Manual CRUD Operations ======================

    public Schedule addManualSlot(Schedule s) {
        // Ensure Course is managed
        if (s.getCourse() != null && s.getCourse().getId() != null) {
            Course c = courseRepo.findById(s.getCourse().getId())
                    .orElseThrow(() -> new RuntimeException("Course with ID " + s.getCourse().getId() + " not found"));
            s.setCourse(c);
        } else {
             throw new IllegalArgumentException("Course ID is required");
        }

        // Validate conflicts using time-range overlap
        if (hasConflict(s)) {
            throw new IllegalArgumentException("Conflict detected: This slot conflicts with an existing schedule.");
        }
        return scheduleRepo.save(s);
    }

    public Schedule updateManualSlot(Long id, Schedule updatedSchedule) {
        Schedule existing = scheduleRepo.findById(id).orElseThrow(() -> new RuntimeException("Schedule not found"));

        updatedSchedule.setSemester(existing.getSemester());

        // Check conflicts excluding the current slot using time-range overlap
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

    // ====================== CSP Solver: MRV + Forward Checking ======================

    /**
     * Backtracking search enhanced with:
     * - MRV (Minimum Remaining Values) heuristic for variable selection
     * - Forward Checking to prune domains of unassigned variables after each assignment
     */
    private boolean backtrackingSearch(List<CSPVariable> variables, Map<Long, TimeSlot> assignment, List<Schedule> existingSchedules) {
        if (assignment.size() == variables.size()) {
            return true; // All variables assigned
        }

        // MRV: Select the unassigned variable with the fewest remaining values
        CSPVariable var = selectMRV(variables, assignment);
        if (var == null || var.domain.isEmpty()) {
            return false;
        }

        for (TimeSlot value : new ArrayList<>(var.domain)) {
            if (isConsistent(var, value, assignment, variables, existingSchedules)) {
                assignment.put(var.course.getId(), value);

                // Forward Checking: prune conflicting values from unassigned variables' domains
                Map<Long, List<TimeSlot>> savedDomains = forwardCheck(var, value, assignment, variables, existingSchedules);
                if (savedDomains != null) {
                    if (backtrackingSearch(variables, assignment, existingSchedules)) {
                        return true;
                    }
                    // Restore pruned domains on backtrack
                    for (Map.Entry<Long, List<TimeSlot>> entry : savedDomains.entrySet()) {
                        for (CSPVariable v : variables) {
                            if (v.course.getId().equals(entry.getKey())) {
                                v.domain = entry.getValue();
                                break;
                            }
                        }
                    }
                }

                assignment.remove(var.course.getId());
            }
        }
        return false;
    }

    /**
     * MRV Heuristic: pick the unassigned variable with the smallest remaining domain.
     * Ties are broken arbitrarily (first encountered).
     */
    private CSPVariable selectMRV(List<CSPVariable> variables, Map<Long, TimeSlot> assignment) {
        CSPVariable best = null;
        int minSize = Integer.MAX_VALUE;
        for (CSPVariable v : variables) {
            if (!assignment.containsKey(v.course.getId()) && v.domain.size() < minSize) {
                minSize = v.domain.size();
                best = v;
            }
        }
        return best;
    }

    /**
     * Forward Checking: after assigning `value` to `var`, prune conflicting values
     * from the domains of all other unassigned variables.
     *
     * @return Map of saved original domains for pruned variables (for backtracking),
     *         or null if any domain becomes empty (dead end detected).
     */
    private Map<Long, List<TimeSlot>> forwardCheck(CSPVariable var, TimeSlot value,
            Map<Long, TimeSlot> assignment, List<CSPVariable> variables, List<Schedule> existingSchedules) {
        Map<Long, List<TimeSlot>> savedDomains = new HashMap<>();

        for (CSPVariable other : variables) {
            if (other == var || assignment.containsKey(other.course.getId())) continue;

            List<TimeSlot> newDomain = new ArrayList<>();
            for (TimeSlot slot : other.domain) {
                if (isConsistent(other, slot, assignment, variables, existingSchedules)) {
                    newDomain.add(slot);
                }
            }

            if (newDomain.size() < other.domain.size()) {
                savedDomains.put(other.course.getId(), new ArrayList<>(other.domain));
                other.domain = newDomain;
            }

            if (other.domain.isEmpty()) {
                return null; // Dead end — some variable has no valid values left
            }
        }
        return savedDomains;
    }

    // ====================== Consistency & Conflict Detection ======================

    /**
     * Check whether assigning `value` to `var` is consistent with the current assignment
     * and with existing DB schedules from other academic years.
     *
     * Uses TIME-RANGE OVERLAP detection instead of exact time matching.
     */
    private boolean isConsistent(CSPVariable var, TimeSlot value, Map<Long, TimeSlot> assignment,
            List<CSPVariable> allVars, List<Schedule> existingSchedules) {

        // 1. Check against currently building assignment (Internal Consistency)
        for (Map.Entry<Long, TimeSlot> entry : assignment.entrySet()) {
            Long assignedCourseId = entry.getKey();
            TimeSlot assignedSlot = entry.getValue();

            Course assignedCourse = allVars.stream()
                    .filter(v -> v.course.getId().equals(assignedCourseId))
                    .findFirst().map(v -> v.course).orElse(null);

            // For courses in the SAME academic year, prohibit overlapping time ranges
            if (value.day.equals(assignedSlot.day) && hasTimeOverlap(value, assignedSlot)) {
                return false;
            }

            // Room and instructor conflict check (also uses time-range overlap)
            if (isConflict(value, var.course, assignedSlot, assignedCourse)) {
                return false;
            }
        }

        // 2. Check against existing schedules in DB (Global Consistency across years/manual slots)
        for (Schedule existing : existingSchedules) {
            String existStart = existing.getStartTime();
            String existEnd = existing.getEndTime();
            String valueEnd = calculateEndTime(value.time, value.duration);

            if (value.day.equals(existing.getDayOfWeek())
                    && hasTimeOverlap(value.time, valueEnd, existStart, existEnd)) {
                // Room conflict: same room + overlapping time
                if (value.room.equals(existing.getRoom())) {
                    return false;
                }
                // Instructor conflict: overlapping time + shared doctor
                if (var.course.getDoctors() != null && existing.getCourse() != null
                        && existing.getCourse().getDoctors() != null) {
                    boolean hasCommonDoctor = var.course.getDoctors().stream()
                            .anyMatch(d1 -> existing.getCourse().getDoctors().stream()
                                    .anyMatch(d2 -> d1.getId().equals(d2.getId())));
                    if (hasCommonDoctor) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    /**
     * Room and instructor conflict check between two TimeSlots.
     * Uses TIME-RANGE OVERLAP instead of exact time matching.
     */
    private boolean isConflict(TimeSlot slot1, Course course1, TimeSlot slot2, Course course2) {
        if (!slot1.day.equals(slot2.day)) return false;
        if (!hasTimeOverlap(slot1, slot2)) return false;

        // Room Conflict: same room + overlapping time on same day
        if (slot1.room.equals(slot2.room)) {
            return true;
        }

        // Instructor Conflict: shared instructor + overlapping time on same day
        if (course1.getDoctors() != null && course2.getDoctors() != null) {
            boolean hasCommonDoctor = course1.getDoctors().stream()
                    .anyMatch(d1 -> course2.getDoctors().stream()
                            .anyMatch(d2 -> d1.getId().equals(d2.getId())));
            if (hasCommonDoctor) {
                return true;
            }
        }

        return false;
    }

    /**
     * Conflict check for manual add — uses stored start/end times (Schedule entities).
     * Checks time-range overlap for room and instructor conflicts.
     */
    private boolean hasConflict(Schedule s) {
        List<Schedule> others = scheduleRepo.findBySemester(s.getSemester());

        for (Schedule other : others) {
            if (isScheduleConflict(s, other)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Conflict check for manual update — excludes a specific schedule by ID.
     */
    private boolean hasConflictExcluding(Schedule s, Long excludeId) {
        List<Schedule> others = scheduleRepo.findBySemester(s.getSemester());

        for (Schedule other : others) {
            if (other.getId().equals(excludeId)) continue;
            if (isScheduleConflict(s, other)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Determine if two Schedule entities conflict (room or instructor)
     * using their stored start/end time ranges.
     */
    private boolean isScheduleConflict(Schedule s1, Schedule s2) {
        if (!s1.getDayOfWeek().equals(s2.getDayOfWeek())) return false;
        if (!hasTimeOverlap(s1.getStartTime(), s1.getEndTime(), s2.getStartTime(), s2.getEndTime())) return false;

        // Room conflict
        if (s1.getRoom().equals(s2.getRoom())) return true;

        // Instructor conflict
        if (s1.getCourse() != null && s2.getCourse() != null
                && s1.getCourse().getDoctors() != null && s2.getCourse().getDoctors() != null) {
            return s1.getCourse().getDoctors().stream()
                    .anyMatch(d1 -> s2.getCourse().getDoctors().stream()
                            .anyMatch(d2 -> d1.getId().equals(d2.getId())));
        }
        return false;
    }

    // ====================== Time Overlap Helpers ======================

    /**
     * Check if two TimeSlots (with duration) have overlapping time ranges.
     * Two ranges [s1, e1) and [s2, e2) overlap iff s1 < e2 AND s2 < e1.
     */
    private boolean hasTimeOverlap(TimeSlot slot1, TimeSlot slot2) {
        return hasTimeOverlap(slot1.time, slot1.duration, slot2.time, slot2.duration);
    }

    /**
     * Core overlap check: two time ranges [start1, start1+dur1) and [start2, start2+dur2)
     * overlap iff start1 < end2 AND start2 < end1.
     */
    private boolean hasTimeOverlap(String start1, double dur1, String start2, double dur2) {
        int s1 = toMinutes(start1);
        int e1 = s1 + (int)(dur1 * 60);
        int s2 = toMinutes(start2);
        int e2 = s2 + (int)(dur2 * 60);
        return s1 < e2 && s2 < e1;
    }

    /**
     * Overlap check using explicit end time strings (for Schedule entities with stored endTime).
     */
    private boolean hasTimeOverlap(String start1, String end1, String start2, String end2) {
        int s1 = toMinutes(start1);
        int e1 = toMinutes(end1);
        int s2 = toMinutes(start2);
        int e2 = toMinutes(end2);
        return s1 < e2 && s2 < e1;
    }

    // ====================== Utility Methods ======================

    private int toMinutes(String time) {
        try {
            String[] parts = time.split(":");
            return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        } catch (Exception e) {
            return 0;
        }
    }

    private String calculateEndTime(String startTime, double durationHours) {
        try {
            int totalMinutes = toMinutes(startTime) + (int)(durationHours * 60);
            int hour = totalMinutes / 60;
            int minute = totalMinutes % 60;
            return String.format("%02d:%02d", hour, minute);
        } catch (Exception e) {
            return startTime;
        }
    }

    // =============== SMART DAY DISTRIBUTION HELPERS ===============

    /**
     * Calculate required days based on course count for optimal distribution
     * 1-4 courses -> 1 day
     * 5-8 courses -> 2 days
     * 9-12 courses -> 3 days
     * 13-16 courses -> 4 days
     * 17+ courses -> 5 days (max)
     */
    private int calculateRequiredDays(int courseCount) {
        if (courseCount <= 4) return 1;
        if (courseCount <= 8) return 2;
        if (courseCount <= 12) return 3;
        if (courseCount <= 16) return 4;
        return 5;
    }

    /**
     * Select N random days from the available days list.
     */
    private List<String> selectRandomDays(int requiredDays, List<String> availableDays) {
        List<String> shuffled = new ArrayList<>(availableDays);
        Collections.shuffle(shuffled);
        int actualDays = Math.min(requiredDays, shuffled.size());
        return shuffled.subList(0, actualDays);
    }

    // ====================== Inner Classes ======================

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
        double duration; // duration in hours (e.g. 1.0, 1.5, 2.0)

        public TimeSlot(String day, String time, String room) {
            this(day, time, room, 1.0);
        }

        public TimeSlot(String day, String time, String room, double duration) {
            this.day = day;
            this.time = time;
            this.room = room;
            this.duration = duration;
        }
    }
}
