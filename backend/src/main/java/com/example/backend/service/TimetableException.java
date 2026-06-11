package com.example.backend.service;

import java.util.ArrayList;
import java.util.List;

/**
 * Structured exception thrown when timetable generation fails.
 * Contains detailed information about which courses could not be scheduled
 * and the specific constraints that prevented their placement.
 */
public class TimetableException extends RuntimeException {

    private final List<CourseFailure> failedCourses;
    private final List<String> scheduledCourses;

    private TimetableException(String message, List<CourseFailure> failedCourses, List<String> scheduledCourses) {
        super(message);
        this.failedCourses = failedCourses;
        this.scheduledCourses = scheduledCourses;
    }

    public List<CourseFailure> getFailedCourses() {
        return failedCourses;
    }

    public List<String> getScheduledCourses() {
        return scheduledCourses;
    }

    public static Builder builder() {
        return new Builder();
    }

    // ---- Builder ----

    public static class Builder {
        private final List<CourseFailure> failedCourses = new ArrayList<>();
        private final List<String> scheduledCourses = new ArrayList<>();

        public Builder addFailedCourse(CourseFailure failure) {
            failedCourses.add(failure);
            return this;
        }

        public Builder addScheduledCourse(String courseCode) {
            scheduledCourses.add(courseCode);
            return this;
        }

        public TimetableException build() {
            StringBuilder sb = new StringBuilder("Timetable generation failed. ");

            if (!failedCourses.isEmpty()) {
                sb.append("Could not schedule ").append(failedCourses.size()).append(" course(s):\n");
                for (CourseFailure f : failedCourses) {
                    sb.append("  - ").append(f).append("\n");
                }
            }

            if (!scheduledCourses.isEmpty()) {
                sb.append("Successfully scheduled: ").append(String.join(", ", scheduledCourses)).append(".");
            }

            return new TimetableException(sb.toString().trim(), failedCourses, scheduledCourses);
        }
    }

    // ---- CourseFailure ----

    public static class CourseFailure {
        private final String courseCode;
        private final String courseName;
        private final List<ConstraintInfo> blockedSlots;

        public CourseFailure(String courseCode, String courseName, List<ConstraintInfo> blockedSlots) {
            this.courseCode = courseCode;
            this.courseName = courseName;
            this.blockedSlots = blockedSlots;
        }

        public String getCourseCode() { return courseCode; }
        public String getCourseName() { return courseName; }
        public List<ConstraintInfo> getBlockedSlots() { return blockedSlots; }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append(courseCode).append(" (").append(courseName).append("): ");
            if (blockedSlots.isEmpty()) {
                sb.append("no available slots (all filtered out by constraints)");
            } else {
                sb.append(blockedSlots.size()).append(" slot(s) blocked — ");
                for (int i = 0; i < Math.min(5, blockedSlots.size()); i++) {
                    if (i > 0) sb.append("; ");
                    sb.append(blockedSlots.get(i));
                }
                if (blockedSlots.size() > 5) {
                    sb.append("; ... and ").append(blockedSlots.size() - 5).append(" more");
                }
            }
            return sb.toString();
        }
    }

    // ---- ConstraintInfo ----

    public static class ConstraintInfo {
        private final String slot;
        private final ConstraintType type;
        private final String conflictingCourse;
        private final String details;

        public ConstraintInfo(String slot, ConstraintType type, String conflictingCourse, String details) {
            this.slot = slot;
            this.type = type;
            this.conflictingCourse = conflictingCourse;
            this.details = details;
        }

        public String getSlot() { return slot; }
        public ConstraintType getType() { return type; }
        public String getConflictingCourse() { return conflictingCourse; }
        public String getDetails() { return details; }

        @Override
        public String toString() {
            return "[" + slot + "] " + type.label
                    + (conflictingCourse != null ? " (conflicts with " + conflictingCourse + ")" : "")
                    + (details != null ? ": " + details : "");
        }
    }

    // ---- ConstraintType ----

    public enum ConstraintType {
        ROOM_CONFLICT("room already occupied"),
        INSTRUCTOR_CONFLICT("instructor already teaching"),
        STUDENT_TIME_CONFLICT("overlaps with another course in the same batch"),
        EXISTING_SCHEDULE_CONFLICT("conflicts with an existing schedule in the database");

        final String label;
        ConstraintType(String label) { this.label = label; }
        public String getLabel() { return label; }
    }
}
