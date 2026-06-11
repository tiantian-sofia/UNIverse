package com.example.backend.service;

import com.example.backend.dto.request.TimetableRequest;
import com.example.backend.entity.Course;
import com.example.backend.entity.Department;
import com.example.backend.entity.Doctor;
import com.example.backend.entity.Schedule;
import com.example.backend.exception.TimetableGenerationException;
import com.example.backend.repository.CourseRepo;
import com.example.backend.repository.ScheduleRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScheduleServiceTest {

    @Mock
    private ScheduleRepo scheduleRepo;

    @Mock
    private CourseRepo courseRepo;

    @InjectMocks
    private ScheduleService scheduleService;

    private Department department;

    @BeforeEach
    void setUp() {
        department = new Department();
        department.setName("CS");
    }

    // =============== HELPER METHODS ===============

    private Course makeCourse(long id, String code) {
        Course c = new Course(id, code, code + " Name", 3, "Fall", "desc", department);
        c.setDoctors(new HashSet<>());
        return c;
    }

    private Doctor makeDoctor(long id, String name) {
        Doctor d = new Doctor();
        d.setId(id);
        d.setName(name);
        d.setEmail(name.toLowerCase().replace(" ", ".") + "@test.com");
        d.setCourses(new HashSet<>());
        return d;
    }

    private TimetableRequest makeRequest(List<Long> courseIds, List<String> rooms,
                                         List<String> days, List<String> timeSlots) {
        TimetableRequest req = new TimetableRequest();
        req.setCourseIds(courseIds);
        req.setRooms(rooms);
        req.setDays(days);
        req.setTimeSlots(timeSlots);
        req.setSemester("Fall");
        req.setAcademicYear("2024");
        return req;
    }

    private void stubRepos(List<Course> courses) {
        when(courseRepo.findAllById(any())).thenReturn(courses);
        when(scheduleRepo.findBySemester(any())).thenReturn(Collections.emptyList());
        when(scheduleRepo.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    // =============== SOLVABLE SCENARIOS ===============

    @Test
    void generateTimetable_solvable_basic() {
        Course c1 = makeCourse(1L, "CS101");
        Course c2 = makeCourse(2L, "CS102");
        Course c3 = makeCourse(3L, "CS103");
        List<Course> courses = List.of(c1, c2, c3);

        stubRepos(courses);

        TimetableRequest req = makeRequest(
                List.of(1L, 2L, 3L),
                List.of("RoomA"),
                List.of("Monday", "Tuesday", "Wednesday"),
                List.of("09:00", "10:00", "11:00")
        );

        List<Schedule> result = scheduleService.generateTimetable(req);

        assertEquals(3, result.size());
        // All courses should be scheduled
        Set<Long> scheduledCourseIds = new HashSet<>();
        for (Schedule s : result) {
            scheduledCourseIds.add(s.getCourse().getId());
            assertNotNull(s.getDayOfWeek());
            assertNotNull(s.getStartTime());
            assertNotNull(s.getRoom());
        }
        assertEquals(Set.of(1L, 2L, 3L), scheduledCourseIds);
    }

    @Test
    void generateTimetable_solvable_withFixedRooms() {
        Course c1 = makeCourse(1L, "CS101");
        Course c2 = makeCourse(2L, "CS102");
        List<Course> courses = List.of(c1, c2);

        stubRepos(courses);

        TimetableRequest req = makeRequest(
                List.of(1L, 2L),
                List.of("RoomA", "RoomB"),
                List.of("Monday"),
                List.of("09:00", "10:00")
        );
        req.setFixedRooms(Map.of(1L, "RoomB"));

        List<Schedule> result = scheduleService.generateTimetable(req);

        assertEquals(2, result.size());
        // CS101 should be in RoomB
        Schedule cs101 = result.stream().filter(s -> s.getCourse().getId() == 1L).findFirst().orElseThrow();
        assertEquals("RoomB", cs101.getRoom());
    }

    @Test
    void generateTimetable_solvable_withSharedInstructor() {
        Doctor dr = makeDoctor(1L, "Dr Smith");
        Course c1 = makeCourse(1L, "CS101");
        Course c2 = makeCourse(2L, "CS102");
        c1.setDoctors(Set.of(dr));
        c2.setDoctors(Set.of(dr));
        List<Course> courses = List.of(c1, c2);

        stubRepos(courses);

        // 2 time slots, 1 room — solvable because instructor gets different times
        TimetableRequest req = makeRequest(
                List.of(1L, 2L),
                List.of("RoomA"),
                List.of("Monday"),
                List.of("09:00", "10:00")
        );

        List<Schedule> result = scheduleService.generateTimetable(req);

        assertEquals(2, result.size());
        // They must be at different times (same instructor can't teach two at once)
        assertNotEquals(result.get(0).getStartTime(), result.get(1).getStartTime());
    }

    // =============== UNSOLVABLE SCENARIOS ===============

    @Test
    void generateTimetable_unsolvable_insufficientSlots() {
        Course c1 = makeCourse(1L, "CS101");
        Course c2 = makeCourse(2L, "CS102");
        Course c3 = makeCourse(3L, "CS103");
        List<Course> courses = List.of(c1, c2, c3);

        when(courseRepo.findAllById(any())).thenReturn(courses);
        when(scheduleRepo.findBySemester(any())).thenReturn(Collections.emptyList());

        // Only 1 day × 1 time × 1 room = 1 slot for 3 courses
        TimetableRequest req = makeRequest(
                List.of(1L, 2L, 3L),
                List.of("RoomA"),
                List.of("Monday"),
                List.of("09:00")
        );

        TimetableGenerationException ex = assertThrows(
                TimetableGenerationException.class,
                () -> scheduleService.generateTimetable(req)
        );

        assertTrue(ex.getUnscheduledCourses().size() >= 2,
                "At least 2 courses should be unscheduled");
        assertEquals(3, ex.getTotalCourses());

        // Verify structured error body
        Map<String, Object> body = ex.getBody();
        assertEquals("TimetableGenerationFailed", body.get("error"));
        assertNotNull(body.get("unscheduledCourses"));
    }

    @Test
    void generateTimetable_unsolvable_instructorConflict() {
        Doctor dr = makeDoctor(1L, "Dr Smith");
        Course c1 = makeCourse(1L, "CS101");
        Course c2 = makeCourse(2L, "CS102");
        c1.setDoctors(Set.of(dr));
        c2.setDoctors(Set.of(dr));
        List<Course> courses = List.of(c1, c2);

        when(courseRepo.findAllById(any())).thenReturn(courses);
        when(scheduleRepo.findBySemester(any())).thenReturn(Collections.emptyList());

        // Same instructor, 1 time slot — impossible
        TimetableRequest req = makeRequest(
                List.of(1L, 2L),
                List.of("RoomA", "RoomB"),
                List.of("Monday"),
                List.of("09:00")
        );

        TimetableGenerationException ex = assertThrows(
                TimetableGenerationException.class,
                () -> scheduleService.generateTimetable(req)
        );

        assertFalse(ex.getUnscheduledCourses().isEmpty());
        // The error should mention instructor conflict
        String message = ex.getMessage();
        assertTrue(message.contains("CS101") || message.contains("CS102"),
                "Error should reference the conflicting course codes");
    }

    @Test
    void generateTimetable_unsolvable_errorContainsCourseDetails() {
        Course c1 = makeCourse(1L, "MATH201");
        Course c2 = makeCourse(2L, "PHYS301");
        Course c3 = makeCourse(3L, "CHEM401");
        List<Course> courses = List.of(c1, c2, c3);

        when(courseRepo.findAllById(any())).thenReturn(courses);
        when(scheduleRepo.findBySemester(any())).thenReturn(Collections.emptyList());

        // 1 slot for 3 courses — 2 must fail
        TimetableRequest req = makeRequest(
                List.of(1L, 2L, 3L),
                List.of("RoomA"),
                List.of("Monday"),
                List.of("09:00")
        );

        TimetableGenerationException ex = assertThrows(
                TimetableGenerationException.class,
                () -> scheduleService.generateTimetable(req)
        );

        // Verify each unscheduled course has reasons
        for (var uc : ex.getUnscheduledCourses()) {
            assertNotNull(uc.courseId(), "Course ID should be present");
            assertNotNull(uc.courseCode(), "Course code should be present");
            assertFalse(uc.reasons().isEmpty(), "Each unscheduled course should have at least one reason");
        }

        // Verify body structure for API response
        Map<String, Object> body = ex.getBody();
        assertEquals(3, body.get("totalCourses"));
        assertTrue((int) body.get("scheduledCount") < 3);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> details = (List<Map<String, Object>>) body.get("unscheduledCourses");
        assertFalse(details.isEmpty());
        for (Map<String, Object> d : details) {
            assertNotNull(d.get("courseId"));
            assertNotNull(d.get("courseCode"));
            assertNotNull(d.get("reasons"));
        }
    }

    // =============== REPRODUCIBILITY ===============

    @Test
    void generateTimetable_reproducible_sameInputSameOutput() {
        Course c1 = makeCourse(1L, "CS101");
        Course c2 = makeCourse(2L, "CS102");
        Course c3 = makeCourse(3L, "CS103");
        Course c4 = makeCourse(4L, "CS104");
        List<Course> courses = List.of(c1, c2, c3, c4);

        TimetableRequest req = makeRequest(
                List.of(1L, 2L, 3L, 4L),
                List.of("RoomA", "RoomB"),
                List.of("Monday", "Tuesday", "Wednesday"),
                List.of("09:00", "10:00", "11:00", "12:00")
        );

        // Run twice
        List<List<Schedule>> runs = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            when(courseRepo.findAllById(any())).thenReturn(new ArrayList<>(courses));
            when(scheduleRepo.findBySemester(any())).thenReturn(Collections.emptyList());
            when(scheduleRepo.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

            runs.add(scheduleService.generateTimetable(req));
        }

        List<Schedule> run1 = runs.get(0);
        List<Schedule> run2 = runs.get(1);

        assertEquals(run1.size(), run2.size(), "Both runs should produce the same number of schedules");

        for (int i = 0; i < run1.size(); i++) {
            Schedule s1 = run1.get(i);
            Schedule s2 = run2.get(i);
            assertEquals(s1.getCourse().getId(), s2.getCourse().getId(),
                    "Course order should be identical");
            assertEquals(s1.getDayOfWeek(), s2.getDayOfWeek(),
                    "Day assignment should be identical for " + s1.getCourse().getCourseCode());
            assertEquals(s1.getStartTime(), s2.getStartTime(),
                    "Time assignment should be identical for " + s1.getCourse().getCourseCode());
            assertEquals(s1.getRoom(), s2.getRoom(),
                    "Room assignment should be identical for " + s1.getCourse().getCourseCode());
        }
    }

    @Test
    void generateTimetable_reproducible_daySelectionIsDeterministic() {
        // Even with many days to choose from, selection should be deterministic (sorted, not random)
        Course c1 = makeCourse(1L, "CS101");
        List<Course> courses = List.of(c1);

        TimetableRequest req = makeRequest(
                List.of(1L),
                List.of("RoomA"),
                List.of("Friday", "Wednesday", "Monday", "Thursday", "Tuesday"),
                List.of("09:00")
        );

        List<List<Schedule>> runs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            when(courseRepo.findAllById(any())).thenReturn(new ArrayList<>(courses));
            when(scheduleRepo.findBySemester(any())).thenReturn(Collections.emptyList());
            when(scheduleRepo.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));

            runs.add(scheduleService.generateTimetable(req));
        }

        // All three runs should pick the same day
        String day1 = runs.get(0).get(0).getDayOfWeek();
        String day2 = runs.get(1).get(0).getDayOfWeek();
        String day3 = runs.get(2).get(0).getDayOfWeek();
        assertEquals(day1, day2);
        assertEquals(day2, day3);
    }
}
