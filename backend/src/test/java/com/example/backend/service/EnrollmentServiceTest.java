package com.example.backend.service;

import com.example.backend.dto.response.ApiResponse;
import com.example.backend.entity.Course;
import com.example.backend.entity.CourseEnrollment;
import com.example.backend.entity.Student;
import com.example.backend.repository.AssignmentSubmissionRepo;
import com.example.backend.repository.CourseEnrollmentRepo;
import com.example.backend.repository.CourseRepo;
import com.example.backend.repository.StudentRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for StudentService.enrollInCourse() and unenrollFromCourse().
 * Validates duplicate detection, capacity enforcement, course-status checks,
 * and resilience to concurrent duplicate inserts.
 */
@ExtendWith(MockitoExtension.class)
class EnrollmentServiceTest {

    @Mock private StudentRepo studentRepo;
    @Mock private CourseRepo courseRepo;
    @Mock private CourseEnrollmentRepo enrollmentRepo;
    @Mock private AssignmentSubmissionRepo submissionRepo;

    @InjectMocks
    private StudentService studentService;

    private Student student;
    private Course course;

    @BeforeEach
    void setUp() {
        student = new Student();
        student.setName("Test Student");
        student.setEmail("test@example.com");
        student.setHashedPassword("hash");

        course = new Course();
        course.setCourseCode("CS101");
        course.setName("Intro to CS");
        course.setCredits(3);
        course.setCapacity(30);
        course.setStatus("Open");
    }

    @Test
    void enrollSucceedsWhenOpenWithCapacity() {
        when(studentRepo.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(course));
        when(enrollmentRepo.existsByStudentAndCourse(student, course)).thenReturn(false);
        when(enrollmentRepo.countByCourse(course)).thenReturn(5L);
        when(enrollmentRepo.save(any(CourseEnrollment.class))).thenAnswer(inv -> inv.getArgument(0));

        ApiResponse<String> response = studentService.enrollInCourse(1L, 1L);

        assertEquals(200, response.getStatusCode());
        assertTrue(response.isSuccess());
        verify(enrollmentRepo).save(any(CourseEnrollment.class));
    }

    @Test
    void enrollRejectsDuplicateEnrollment() {
        when(studentRepo.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(course));
        when(enrollmentRepo.existsByStudentAndCourse(student, course)).thenReturn(true);

        ApiResponse<String> response = studentService.enrollInCourse(1L, 1L);

        assertEquals(409, response.getStatusCode());
        assertTrue(response.getMessage().contains("already enrolled"));
        verify(enrollmentRepo, never()).save(any());
    }

    @Test
    void enrollRejectsWhenCourseIsFull() {
        course.setCapacity(2);
        when(studentRepo.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(course));
        when(enrollmentRepo.existsByStudentAndCourse(student, course)).thenReturn(false);
        when(enrollmentRepo.countByCourse(course)).thenReturn(2L);

        ApiResponse<String> response = studentService.enrollInCourse(1L, 1L);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getMessage().contains("full") || response.getMessage().contains("capacity"));
        verify(enrollmentRepo, never()).save(any());
    }

    @Test
    void enrollRejectsWhenCourseIsClosed() {
        course.setStatus("Closed");
        when(studentRepo.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(course));

        ApiResponse<String> response = studentService.enrollInCourse(1L, 1L);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getMessage().contains("not open"));
        verify(enrollmentRepo, never()).save(any());
    }

    @Test
    void enrollReturnsNotFoundWhenStudentMissing() {
        when(studentRepo.findById(999L)).thenReturn(Optional.empty());

        ApiResponse<String> response = studentService.enrollInCourse(999L, 1L);

        assertEquals(404, response.getStatusCode());
        verify(enrollmentRepo, never()).save(any());
    }

    @Test
    void enrollReturnsNotFoundWhenCourseMissing() {
        when(studentRepo.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepo.findByIdForUpdate(999L)).thenReturn(Optional.empty());

        ApiResponse<String> response = studentService.enrollInCourse(1L, 999L);

        assertEquals(404, response.getStatusCode());
        verify(enrollmentRepo, never()).save(any());
    }

    @Test
    void enrollHandlesConcurrentDuplicateViaUniqueConstraint() {
        // Simulate race: existsByStudentAndCourse returns false (both threads pass the check),
        // but save throws DataIntegrityViolationException because the other thread inserted first.
        when(studentRepo.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(course));
        when(enrollmentRepo.existsByStudentAndCourse(student, course)).thenReturn(false);
        when(enrollmentRepo.countByCourse(course)).thenReturn(5L);
        when(enrollmentRepo.save(any(CourseEnrollment.class)))
                .thenThrow(new DataIntegrityViolationException("Unique constraint violated"));

        ApiResponse<String> response = studentService.enrollInCourse(1L, 1L);

        assertEquals(409, response.getStatusCode());
        assertTrue(response.getMessage().contains("already enrolled"));
    }

    @Test
    void enrollRejectsWhenExactlyAtCapacity() {
        course.setCapacity(10);
        when(studentRepo.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(course));
        when(enrollmentRepo.existsByStudentAndCourse(student, course)).thenReturn(false);
        when(enrollmentRepo.countByCourse(course)).thenReturn(10L);

        ApiResponse<String> response = studentService.enrollInCourse(1L, 1L);

        assertEquals(400, response.getStatusCode());
        assertTrue(response.getMessage().toLowerCase().contains("full")
                || response.getMessage().toLowerCase().contains("capacity"));
        verify(enrollmentRepo, never()).save(any());
    }

    @Test
    void enrollSucceedsWhenOneSeatLeft() {
        course.setCapacity(10);
        when(studentRepo.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepo.findByIdForUpdate(1L)).thenReturn(Optional.of(course));
        when(enrollmentRepo.existsByStudentAndCourse(student, course)).thenReturn(false);
        when(enrollmentRepo.countByCourse(course)).thenReturn(9L);
        when(enrollmentRepo.save(any(CourseEnrollment.class))).thenAnswer(inv -> inv.getArgument(0));

        ApiResponse<String> response = studentService.enrollInCourse(1L, 1L);

        assertEquals(200, response.getStatusCode());
        assertTrue(response.isSuccess());
        verify(enrollmentRepo).save(any(CourseEnrollment.class));
    }

    @Test
    void unenrollStillWorks() {
        CourseEnrollment enrollment = new CourseEnrollment();
        enrollment.setStudent(student);
        enrollment.setCourse(course);
        when(studentRepo.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepo.findById(1L)).thenReturn(Optional.of(course));
        when(enrollmentRepo.findByStudentAndCourse(student, course)).thenReturn(Optional.of(enrollment));

        ApiResponse<String> response = studentService.unenrollFromCourse(1L, 1L);

        assertEquals(200, response.getStatusCode());
        verify(enrollmentRepo).delete(enrollment);
    }

    @Test
    void unenrollReturnsNotFoundWhenNoEnrollment() {
        when(studentRepo.findById(1L)).thenReturn(Optional.of(student));
        when(courseRepo.findById(1L)).thenReturn(Optional.of(course));
        when(enrollmentRepo.findByStudentAndCourse(student, course)).thenReturn(Optional.empty());

        ApiResponse<String> response = studentService.unenrollFromCourse(1L, 1L);

        assertEquals(404, response.getStatusCode());
        verify(enrollmentRepo, never()).delete(any());
    }
}
