package com.example.backend.exception;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class TimetableGenerationException extends RuntimeException {

    private final List<UnscheduledCourse> unscheduledCourses;
    private final int totalCourses;

    public TimetableGenerationException(List<UnscheduledCourse> unscheduledCourses, int totalCourses) {
        super(buildMessage(unscheduledCourses, totalCourses));
        this.unscheduledCourses = unscheduledCourses;
        this.totalCourses = totalCourses;
    }

    public List<UnscheduledCourse> getUnscheduledCourses() {
        return unscheduledCourses;
    }

    public int getTotalCourses() {
        return totalCourses;
    }

    public Map<String, Object> getBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", "TimetableGenerationFailed");
        body.put("message", getMessage());
        body.put("totalCourses", totalCourses);
        body.put("scheduledCount", totalCourses - unscheduledCourses.size());
        List<Map<String, Object>> details = new ArrayList<>();
        for (UnscheduledCourse uc : unscheduledCourses) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("courseId", uc.courseId());
            entry.put("courseCode", uc.courseCode());
            entry.put("reasons", uc.reasons());
            details.add(entry);
        }
        body.put("unscheduledCourses", details);
        return body;
    }

    private static String buildMessage(List<UnscheduledCourse> unscheduled, int total) {
        StringBuilder sb = new StringBuilder();
        sb.append("Could not schedule ").append(unscheduled.size())
          .append(" of ").append(total).append(" courses: ");
        for (int i = 0; i < unscheduled.size(); i++) {
            if (i > 0) sb.append("; ");
            UnscheduledCourse uc = unscheduled.get(i);
            sb.append(uc.courseCode()).append(" (").append(String.join(", ", uc.reasons())).append(")");
        }
        return sb.toString();
    }

    public record UnscheduledCourse(Long courseId, String courseCode, List<String> reasons) {}
}
