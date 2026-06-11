package com.example.backend.service;

import com.example.backend.dto.request.TimetableRequest;
import com.example.backend.entity.Course;
import com.example.backend.entity.Department;
import com.example.backend.entity.Doctor;
import com.example.backend.entity.Schedule;
import com.example.backend.repository.CourseRepo;
import com.example.backend.repository.ScheduleRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;
import java.util.stream.Collectors;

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
        department.setName("Computer Science");
    }

    // ====================== HELPERS ======================

    private Doctor createDoctor(Long id, String name) {
        Doctor d = new Doctor();
        d.setId(id);
        d.setName(name);
        d.setEmail(name.toLowerCase().replace(" ", ".") + "@uni.edu");
        return d;
    }

    private Course createCourse(Long id, String code, String name, Doctor... doctors) {
        Course c = new Course(id, code, name, 3, "Fall 2025", "", department);
        for (Doctor d : doctors) {
            c.addDoctor(d);
        }
        return c;
    }

    private TimetableRequest buildRequest(List<Long> courseIds, List<String> days,
                                          List<String> timeSlots, List<String> rooms) {
        TimetableRequest req = new TimetableRequest();
        req.setCourseIds(courseIds);
        req.setDays(days);
        req.setTimeSlots(timeSlots);
        req.setRooms(rooms);
        req.setSemester("Fall 2025");
        req.setAcademicYear("2025-2026");
        return req;
    }

    private void mockEmptyExistingSchedules() {
        when(scheduleRepo.findBySemester(anyString())).thenReturn(Collections.emptyList());
    }

    // ====================== SOLVABLE SCENARIOS ======================

    @Test
    void generateTimetable_solvableScenario_generatesCorrectNumberOfSlots() {
        Doctor d1 = createDoctor(1L, "Dr. Smith");
        Doctor d2 = createDoctor(2L, "Dr. Johnson");
        Doctor d3 = createDoctor(3L, "Dr. Williams");

        Course c1 = createCourse(1L, "CS101", "Intro to CS", d1);
        Course c2 = createCourse(2L, "CS201", "Data Structures", d2);
        Course c3 = createCourse(3L, "CS301", "Algorithms", d3);

        when(courseRepo.findAllById(anyList())).thenReturn(Arrays.asList(c1, c2, c3));
        mockEmptyExistingSchedules();
        when(scheduleRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        TimetableRequest request = buildRequest(
                Arrays.asList(1L, 2L, 3L),
                Arrays.asList("Monday", "Tuesday"),
                Arrays.asList("09:00", "10:00"),
                Arrays.asList("Room A", "Room B"));

        List<Schedule> result = scheduleService.generateTimetable(request);

        assertEquals(3, result.size());
    }

    @Test
    void generateTimetable_solvableScenario_noRoomOrInstructorConflicts() {
        Doctor d1 = createDoctor(1L, "Dr. Smith");
        Doctor d2 = createDoctor(2L, "Dr. Johnson");

        Course c1 = createCourse(1L, "CS101", "Intro to CS", d1);
        Course c2 = createCourse(2L, "CS201", "Data Structures", d2);

        when(courseRepo.findAllById(anyList())).thenReturn(Arrays.asList(c1, c2));
        mockEmptyExistingSchedules();
        when(scheduleRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        TimetableRequest request = buildRequest(
                Arrays.asList(1L, 2L),
                Arrays.asList("Monday", "Tuesday"),
                Arrays.asList("09:00", "10:00", "11:00"),
                Arrays.asList("Room A"));

        List<Schedule> result = scheduleService.generateTimetable(request);

        assertEquals(2, result.size());

        // Verify no two courses share the same (day, time) — student time conflict rule
        for (int i = 0; i < result.size(); i++) {
            for (int j = i + 1; j < result.size(); j++) {
                Schedule s1 = result.get(i);
                Schedule s2 = result.get(j);
                boolean sameDayTime = s1.getDayOfWeek().equals(s2.getDayOfWeek())
                        && s1.getStartTime().equals(s2.getStartTime());
                assertFalse(sameDayTime,
                        "Courses " + s1.getCourse().getCourseCode() + " and "
                                + s2.getCourse().getCourseCode()
                                + " share day+time: " + s1.getDayOfWeek() + " " + s1.getStartTime());
            }
        }

        // Verify no room conflict (same room, same day, same time)
        for (int i = 0; i < result.size(); i++) {
            for (int j = i + 1; j < result.size(); j++) {
                Schedule s1 = result.get(i);
                Schedule s2 = result.get(j);
                boolean sameRoomDayTime = s1.getRoom().equals(s2.getRoom())
                        && s1.getDayOfWeek().equals(s2.getDayOfWeek())
                        && s1.getStartTime().equals(s2.getStartTime());
                assertFalse(sameRoomDayTime, "Room conflict between "
                        + s1.getCourse().getCourseCode() + " and " + s2.getCourse().getCourseCode());
            }
        }
    }

    @Test
    void generateTimetable_sharedInstructor_solvable() {
        Doctor sharedDoc = createDoctor(1L, "Dr. Smith");
        Doctor otherDoc = createDoctor(2L, "Dr. Johnson");

        Course c1 = createCourse(1L, "CS101", "Intro to CS", sharedDoc);
        Course c2 = createCourse(2L, "CS201", "Data Structures", otherDoc);
        Course c3 = createCourse(3L, "CS301", "Algorithms", sharedDoc); // shares Dr. Smith with c1

        when(courseRepo.findAllById(anyList())).thenReturn(Arrays.asList(c1, c2, c3));
        mockEmptyExistingSchedules();
        when(scheduleRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        TimetableRequest request = buildRequest(
                Arrays.asList(1L, 2L, 3L),
                Arrays.asList("Monday", "Tuesday", "Wednesday"),
                Arrays.asList("09:00", "10:00", "11:00"),
                Arrays.asList("Room A", "Room B"));

        List<Schedule> result = scheduleService.generateTimetable(request);

        assertEquals(3, result.size());

        // Verify courses sharing an instructor are NOT at the same day+time
        Schedule s1 = result.stream().filter(s -> s.getCourse().getId().equals(1L)).findFirst().orElseThrow();
        Schedule s3 = result.stream().filter(s -> s.getCourse().getId().equals(3L)).findFirst().orElseThrow();

        boolean instructorConflict = s1.getDayOfWeek().equals(s3.getDayOfWeek())
                && s1.getStartTime().equals(s3.getStartTime());
        assertFalse(instructorConflict,
                "CS101 and CS301 share Dr. Smith but are scheduled at the same time");
    }

    @Test
    void generateTimetable_fixedRoomConstraint_coursePlacedInCorrectRoom() {
        Doctor d1 = createDoctor(1L, "Dr. Smith");
        Doctor d2 = createDoctor(2L, "Dr. Johnson");

        Course c1 = createCourse(1L, "CS101", "Intro to CS", d1);
        Course c2 = createCourse(2L, "CS201", "Data Structures", d2);

        when(courseRepo.findAllById(anyList())).thenReturn(Arrays.asList(c1, c2));
        mockEmptyExistingSchedules();
        when(scheduleRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        TimetableRequest request = buildRequest(
                Arrays.asList(1L, 2L),
                Arrays.asList("Monday", "Tuesday"),
                Arrays.asList("09:00", "10:00"),
                Arrays.asList("Room A", "Room B"));
        request.setFixedRooms(Map.of(1L, "Room B"));

        List<Schedule> result = scheduleService.generateTimetable(request);

        assertEquals(2, result.size());

        Schedule cs101Schedule = result.stream()
                .filter(s -> s.getCourse().getId().equals(1L))
                .findFirst().orElseThrow();
        assertEquals("Room B", cs101Schedule.getRoom(),
                "CS101 should be fixed to Room B");
    }

    @Test
    void generateTimetable_singleCourse_alwaysScheduled() {
        Doctor d1 = createDoctor(1L, "Dr. Smith");
        Course c1 = createCourse(1L, "CS101", "Intro to CS", d1);

        when(courseRepo.findAllById(anyList())).thenReturn(List.of(c1));
        mockEmptyExistingSchedules();
        when(scheduleRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        TimetableRequest request = buildRequest(
                List.of(1L),
                List.of("Monday"),
                List.of("09:00"),
                List.of("Room A"));

        List<Schedule> result = scheduleService.generateTimetable(request);

        assertEquals(1, result.size());
        assertEquals("CS101", result.get(0).getCourse().getCourseCode());
        assertEquals("Monday", result.get(0).getDayOfWeek());
        assertEquals("09:00", result.get(0).getStartTime());
        assertEquals("Room A", result.get(0).getRoom());
    }

    @Test
    void generateTimetable_endTimeIsOneHourAfterStart() {
        Doctor d1 = createDoctor(1L, "Dr. Smith");
        Course c1 = createCourse(1L, "CS101", "Intro to CS", d1);

        when(courseRepo.findAllById(anyList())).thenReturn(List.of(c1));
        mockEmptyExistingSchedules();
        when(scheduleRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        TimetableRequest request = buildRequest(
                List.of(1L),
                List.of("Monday"),
                List.of("14:30"),
                List.of("Room A"));

        List<Schedule> result = scheduleService.generateTimetable(request);

        assertEquals(1, result.size());
        assertEquals("15:30", result.get(0).getEndTime());
    }

    // ====================== UNSOLVABLE SCENARIOS ======================

    @Test
    void generateTimetable_tooManyCoursesForSlots_throwsTimetableException() {
        // 5 courses, but only 3 available time slots (1 day × 3 times × 1 room = 3 slots)
        // At most 3 courses can be scheduled (1 per time slot)
        List<Course> courses = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            Doctor d = createDoctor((long) i, "Dr. " + i);
            courses.add(createCourse((long) i, "CS" + i, "Course " + i, d));
        }

        when(courseRepo.findAllById(anyList())).thenReturn(courses);
        mockEmptyExistingSchedules();

        TimetableRequest request = buildRequest(
                Arrays.asList(1L, 2L, 3L, 4L, 5L),
                List.of("Monday"),
                Arrays.asList("09:00", "10:00", "11:00"),
                List.of("Room A"));

        TimetableException ex = assertThrows(TimetableException.class,
                () -> scheduleService.generateTimetable(request));

        assertFalse(ex.getFailedCourses().isEmpty(),
                "Should report at least one failed course");

        // At most 3 courses can be scheduled
        assertTrue(ex.getScheduledCourses().size() <= 3);
        assertEquals(ex.getFailedCourses().size() + ex.getScheduledCourses().size(), 5);

        // Message should contain "Timetable generation failed"
        assertTrue(ex.getMessage().contains("Timetable generation failed"));
    }

    @Test
    void generateTimetable_instructorConflictUnsolvable_throwsWithInstructorConstraint() {
        // 3 courses ALL sharing the same instructor, but only 2 time slots
        // With 2 rooms available, room is NOT the bottleneck — the shared instructor is.
        // Max 2 courses can be scheduled (different times), 3rd must fail due to instructor conflict.
        Doctor sharedDoc = createDoctor(1L, "Dr. Smith");

        Course c1 = createCourse(1L, "CS101", "Intro to CS", sharedDoc);
        Course c2 = createCourse(2L, "CS201", "Data Structures", sharedDoc);
        Course c3 = createCourse(3L, "CS301", "Algorithms", sharedDoc);

        when(courseRepo.findAllById(anyList())).thenReturn(Arrays.asList(c1, c2, c3));
        mockEmptyExistingSchedules();

        TimetableRequest request = buildRequest(
                Arrays.asList(1L, 2L, 3L),
                List.of("Monday"),
                Arrays.asList("09:00", "10:00"),
                Arrays.asList("Room A", "Room B"));

        TimetableException ex = assertThrows(TimetableException.class,
                () -> scheduleService.generateTimetable(request));

        assertFalse(ex.getFailedCourses().isEmpty());

        // The failed course should have an INSTRUCTOR_CONFLICT in its blocked slots.
        // (With 2 rooms the solver can always pick a free room, so the real bottleneck
        // is the shared instructor at the same day+time.)
        boolean hasInstructorConstraint = ex.getFailedCourses().stream()
                .flatMap(f -> f.getBlockedSlots().stream())
                .anyMatch(c -> c.getType() == TimetableException.ConstraintType.INSTRUCTOR_CONFLICT);
        assertTrue(hasInstructorConstraint,
                "Should report INSTRUCTOR_CONFLICT as a blocking constraint");
    }

    @Test
    void generateTimetable_fixedRoomConflictUnsolvable_throwsWithRoomConstraint() {
        // 2 courses both fixed to Room A, but only 1 time slot
        Doctor d1 = createDoctor(1L, "Dr. Smith");
        Doctor d2 = createDoctor(2L, "Dr. Johnson");

        Course c1 = createCourse(1L, "CS101", "Intro to CS", d1);
        Course c2 = createCourse(2L, "CS201", "Data Structures", d2);

        when(courseRepo.findAllById(anyList())).thenReturn(Arrays.asList(c1, c2));
        mockEmptyExistingSchedules();

        TimetableRequest request = buildRequest(
                Arrays.asList(1L, 2L),
                List.of("Monday"),
                List.of("09:00"),
                Arrays.asList("Room A", "Room B"));
        request.setFixedRooms(Map.of(1L, "Room A", 2L, "Room A"));

        TimetableException ex = assertThrows(TimetableException.class,
                () -> scheduleService.generateTimetable(request));

        assertFalse(ex.getFailedCourses().isEmpty());

        // One course gets scheduled, one fails
        assertEquals(1, ex.getScheduledCourses().size());
        assertEquals(1, ex.getFailedCourses().size());
    }

    @Test
    void generateTimetable_existingScheduleConflict_throwsWithExistingScheduleConstraint() {
        Doctor d1 = createDoctor(1L, "Dr. Smith");
        Doctor d2 = createDoctor(2L, "Dr. Johnson");

        Course existingCourse = createCourse(100L, "CS999", "Existing Course", d2);
        Course newCourse = createCourse(1L, "CS101", "Intro to CS", d1);

        when(courseRepo.findAllById(anyList())).thenReturn(List.of(newCourse));

        // Existing schedule in the same semester but different academic year,
        // occupying the ONLY available slot (Monday 09:00 Room A)
        Schedule existingSchedule = new Schedule(
                existingCourse, "Room A", "Monday", "09:00", "10:00", "Fall 2025", "2024-2025");
        when(scheduleRepo.findBySemester("Fall 2025")).thenReturn(List.of(existingSchedule));

        TimetableRequest request = buildRequest(
                List.of(1L),
                List.of("Monday"),
                List.of("09:00"),
                List.of("Room A"));

        TimetableException ex = assertThrows(TimetableException.class,
                () -> scheduleService.generateTimetable(request));

        // The only slot is blocked by the existing schedule
        assertFalse(ex.getFailedCourses().isEmpty());
        boolean hasExistingConflict = ex.getFailedCourses().stream()
                .flatMap(f -> f.getBlockedSlots().stream())
                .anyMatch(c -> c.getType() == TimetableException.ConstraintType.EXISTING_SCHEDULE_CONFLICT);
        assertTrue(hasExistingConflict,
                "Should report EXISTING_SCHEDULE_CONFLICT");
    }

    @Test
    void generateTimetable_unsolvable_errorContainsCourseCodeAndName() {
        Doctor sharedDoc = createDoctor(1L, "Dr. Smith");
        Course c1 = createCourse(1L, "CS101", "Intro to CS", sharedDoc);
        Course c2 = createCourse(2L, "CS201", "Data Structures", sharedDoc);

        when(courseRepo.findAllById(anyList())).thenReturn(Arrays.asList(c1, c2));
        mockEmptyExistingSchedules();

        TimetableRequest request = buildRequest(
                Arrays.asList(1L, 2L),
                List.of("Monday"),
                List.of("09:00"),
                List.of("Room A"));

        TimetableException ex = assertThrows(TimetableException.class,
                () -> scheduleService.generateTimetable(request));

        // One of the courses should appear in failedCourses
        TimetableException.CourseFailure failure = ex.getFailedCourses().get(0);
        assertNotNull(failure.getCourseCode());
        assertNotNull(failure.getCourseName());
        assertFalse(failure.getCourseCode().isEmpty());
        assertFalse(failure.getCourseName().isEmpty());

        // The exception message should contain the failed course code
        assertTrue(ex.getMessage().contains(failure.getCourseCode()),
                "Error message should mention the failed course code: " + failure.getCourseCode());
    }

    // ====================== REPRODUCIBILITY ======================

    @Test
    void generateTimetable_calledTwice_producesIdenticalResults() {
        Doctor d1 = createDoctor(1L, "Dr. Smith");
        Doctor d2 = createDoctor(2L, "Dr. Johnson");
        Doctor d3 = createDoctor(3L, "Dr. Williams");
        Doctor d4 = createDoctor(4L, "Dr. Brown");

        Course c1 = createCourse(1L, "CS101", "Intro to CS", d1);
        Course c2 = createCourse(2L, "CS201", "Data Structures", d2);
        Course c3 = createCourse(3L, "CS301", "Algorithms", d3);
        Course c4 = createCourse(4L, "CS401", "Databases", d4);

        when(courseRepo.findAllById(anyList())).thenReturn(Arrays.asList(c1, c2, c3, c4));
        mockEmptyExistingSchedules();
        when(scheduleRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        TimetableRequest request = buildRequest(
                Arrays.asList(1L, 2L, 3L, 4L),
                Arrays.asList("Monday", "Tuesday", "Wednesday"),
                Arrays.asList("09:00", "10:00", "11:00"),
                Arrays.asList("Room A", "Room B"));

        // First run
        List<Schedule> result1 = scheduleService.generateTimetable(request);

        // Second run (same request object)
        List<Schedule> result2 = scheduleService.generateTimetable(request);

        // Both runs must produce the same number of slots
        assertEquals(result1.size(), result2.size(),
                "Both runs should produce the same number of schedule entries");

        // Compare each entry: same course → same day, time, room
        Map<Long, Schedule> map1 = result1.stream()
                .collect(Collectors.toMap(s -> s.getCourse().getId(), s -> s));
        Map<Long, Schedule> map2 = result2.stream()
                .collect(Collectors.toMap(s -> s.getCourse().getId(), s -> s));

        for (Long courseId : map1.keySet()) {
            Schedule s1 = map1.get(courseId);
            Schedule s2 = map2.get(courseId);
            assertNotNull(s2, "Course " + courseId + " missing in second run");
            assertEquals(s1.getDayOfWeek(), s2.getDayOfWeek(),
                    "Day mismatch for course " + courseId);
            assertEquals(s1.getStartTime(), s2.getStartTime(),
                    "Time mismatch for course " + courseId);
            assertEquals(s1.getRoom(), s2.getRoom(),
                    "Room mismatch for course " + courseId);
        }
    }

    @Test
    void generateTimetable_differentDayOrderInRequest_sameResult() {
        // Even if the caller passes days in a different order, the result should be identical
        Doctor d1 = createDoctor(1L, "Dr. Smith");
        Doctor d2 = createDoctor(2L, "Dr. Johnson");

        Course c1 = createCourse(1L, "CS101", "Intro to CS", d1);
        Course c2 = createCourse(2L, "CS201", "Data Structures", d2);

        when(courseRepo.findAllById(anyList())).thenReturn(Arrays.asList(c1, c2));
        mockEmptyExistingSchedules();
        when(scheduleRepo.saveAll(anyList())).thenAnswer(inv -> inv.getArgument(0));

        TimetableRequest request1 = buildRequest(
                Arrays.asList(1L, 2L),
                Arrays.asList("Monday", "Tuesday", "Wednesday"),
                Arrays.asList("09:00", "10:00"),
                Arrays.asList("Room A"));

        TimetableRequest request2 = buildRequest(
                Arrays.asList(1L, 2L),
                Arrays.asList("Wednesday", "Monday", "Tuesday"), // different order
                Arrays.asList("09:00", "10:00"),
                Arrays.asList("Room A"));

        List<Schedule> result1 = scheduleService.generateTimetable(request1);
        List<Schedule> result2 = scheduleService.generateTimetable(request2);

        Map<Long, Schedule> map1 = result1.stream()
                .collect(Collectors.toMap(s -> s.getCourse().getId(), s -> s));
        Map<Long, Schedule> map2 = result2.stream()
                .collect(Collectors.toMap(s -> s.getCourse().getId(), s -> s));

        for (Long courseId : map1.keySet()) {
            Schedule s1 = map1.get(courseId);
            Schedule s2 = map2.get(courseId);
            assertEquals(s1.getDayOfWeek(), s2.getDayOfWeek(),
                    "Day mismatch for course " + courseId + " (input day order should not matter)");
            assertEquals(s1.getStartTime(), s2.getStartTime(),
                    "Time mismatch for course " + courseId);
            assertEquals(s1.getRoom(), s2.getRoom(),
                    "Room mismatch for course " + courseId);
        }
    }

    // ====================== EDGE CASES ======================

    @Test
    void generateTimetable_noCoursesRequested_returnsEmptyList() {
        when(courseRepo.findAllById(anyList())).thenReturn(Collections.emptyList());
        mockEmptyExistingSchedules();

        TimetableRequest request = buildRequest(
                Collections.emptyList(),
                List.of("Monday"),
                List.of("09:00"),
                List.of("Room A"));

        List<Schedule> result = scheduleService.generateTimetable(request);

        assertTrue(result.isEmpty());
    }

    @Test
    void getSchedule_withAcademicYear_callsCorrectRepoMethod() {
        scheduleService.getSchedule("Fall 2025", "2025-2026");
        verify(scheduleRepo).findBySemesterAndAcademicYear("Fall 2025", "2025-2026");
    }

    @Test
    void getSchedule_withoutAcademicYear_callsCorrectRepoMethod() {
        scheduleService.getSchedule("Fall 2025", null);
        verify(scheduleRepo).findBySemester("Fall 2025");
    }

    @Test
    void getSchedule_withEmptyAcademicYear_callsCorrectRepoMethod() {
        scheduleService.getSchedule("Fall 2025", "");
        verify(scheduleRepo).findBySemester("Fall 2025");
    }
}
