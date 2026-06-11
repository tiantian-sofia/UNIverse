package com.example.backend.entity;

import com.example.backend.repository.CourseEnrollmentRepo;
import com.example.backend.repository.CourseRepo;
import com.example.backend.repository.DepartmentRepo;
import com.example.backend.repository.StudentRepo;
import com.example.backend.repository.SupervisorRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Integration tests for CourseEnrollment repository.
 * Validates the unique constraint on (student_id, course_id) and
 * the countByCourse query used for capacity enforcement.
 */
@DataJpaTest
public class EnrollmentRepositoryTest {

    @Autowired private CourseEnrollmentRepo enrollmentRepo;
    @Autowired private CourseRepo courseRepo;
    @Autowired private StudentRepo studentRepo;
    @Autowired private DepartmentRepo departmentRepo;
    @Autowired private SupervisorRepo supervisorRepo;

    private Student student1;
    private Student student2;
    private Course course;

    @BeforeEach
    void setUp() {
        enrollmentRepo.deleteAll();
        courseRepo.deleteAll();
        studentRepo.deleteAll();
        departmentRepo.deleteAll();

        Supervisor coordinator = new Supervisor();
        coordinator.setName("Dr. Coord");
        coordinator.setEmail("coord@test.com");
        coordinator.setHashedPassword("pass");
        supervisorRepo.save(coordinator);

        Department dept = new Department();
        dept.setName("CS Dept");
        dept.setCoordinator(coordinator);
        departmentRepo.save(dept);

        student1 = new Student();
        student1.setName("Alice");
        student1.setEmail("alice@test.com");
        student1.setAcademicId(1001);
        student1.setHashedPassword("hash");
        student1.setDepartment(dept);
        studentRepo.save(student1);

        student2 = new Student();
        student2.setName("Bob");
        student2.setEmail("bob@test.com");
        student2.setAcademicId(1002);
        student2.setHashedPassword("hash");
        student2.setDepartment(dept);
        studentRepo.save(student2);

        course = new Course();
        course.setCourseCode("CS101");
        course.setName("Intro to CS");
        course.setCredits(3);
        course.setCapacity(2);
        course.setStatus("Open");
        course.setDepartment(dept);
        courseRepo.save(course);
    }

    @Test
    void uniqueConstraintPreventDuplicateEnrollment() {
        CourseEnrollment e1 = new CourseEnrollment();
        e1.setStudent(student1);
        e1.setCourse(course);
        enrollmentRepo.save(e1);
        enrollmentRepo.flush();

        CourseEnrollment e2 = new CourseEnrollment();
        e2.setStudent(student1);
        e2.setCourse(course);

        assertThrows(DataIntegrityViolationException.class, () -> {
            enrollmentRepo.save(e2);
            enrollmentRepo.flush();
        });
    }

    @Test
    void differentStudentsCanEnrollSameCourse() {
        CourseEnrollment e1 = new CourseEnrollment();
        e1.setStudent(student1);
        e1.setCourse(course);
        enrollmentRepo.save(e1);

        CourseEnrollment e2 = new CourseEnrollment();
        e2.setStudent(student2);
        e2.setCourse(course);
        enrollmentRepo.save(e2);
        enrollmentRepo.flush();

        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(2L);
    }

    @Test
    void sameStudentCanEnrollDifferentCourses() {
        Course course2 = new Course();
        course2.setCourseCode("CS201");
        course2.setName("Data Structures");
        course2.setCredits(3);
        course2.setDepartment(course.getDepartment());
        courseRepo.save(course2);

        CourseEnrollment e1 = new CourseEnrollment();
        e1.setStudent(student1);
        e1.setCourse(course);
        enrollmentRepo.save(e1);

        CourseEnrollment e2 = new CourseEnrollment();
        e2.setStudent(student1);
        e2.setCourse(course2);
        enrollmentRepo.save(e2);
        enrollmentRepo.flush();

        assertThat(enrollmentRepo.findByStudent(student1)).hasSize(2);
    }

    @Test
    void countByCourseReflectsEnrollments() {
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(0L);

        CourseEnrollment e1 = new CourseEnrollment();
        e1.setStudent(student1);
        e1.setCourse(course);
        enrollmentRepo.save(e1);
        enrollmentRepo.flush();
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(1L);

        CourseEnrollment e2 = new CourseEnrollment();
        e2.setStudent(student2);
        e2.setCourse(course);
        enrollmentRepo.save(e2);
        enrollmentRepo.flush();
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(2L);
    }

    @Test
    void existsByStudentAndCourseReturnsCorrectly() {
        assertThat(enrollmentRepo.existsByStudentAndCourse(student1, course)).isFalse();

        CourseEnrollment e = new CourseEnrollment();
        e.setStudent(student1);
        e.setCourse(course);
        enrollmentRepo.save(e);
        enrollmentRepo.flush();

        assertThat(enrollmentRepo.existsByStudentAndCourse(student1, course)).isTrue();
    }
}
