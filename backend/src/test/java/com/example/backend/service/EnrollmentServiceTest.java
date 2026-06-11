package com.example.backend.service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;

import com.example.backend.dto.response.ApiResponse;
import com.example.backend.entity.Course;
import com.example.backend.entity.Department;
import com.example.backend.entity.Student;
import com.example.backend.entity.Supervisor;
import com.example.backend.repository.CourseEnrollmentRepo;
import com.example.backend.repository.CourseRepo;
import com.example.backend.repository.DepartmentRepo;
import com.example.backend.repository.StudentRepo;
import com.example.backend.repository.SupervisorRepo;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
public class EnrollmentServiceTest {

    @Autowired
    private StudentService studentService;

    @Autowired
    private StudentRepo studentRepo;

    @Autowired
    private CourseRepo courseRepo;

    @Autowired
    private CourseEnrollmentRepo enrollmentRepo;

    @Autowired
    private DepartmentRepo departmentRepo;

    @Autowired
    private SupervisorRepo supervisorRepo;

    private static final AtomicLong counter = new AtomicLong(90000);

    private Department department;

    @BeforeEach
    void setUp() {
        long id = counter.incrementAndGet();
        Supervisor supervisor = new Supervisor();
        supervisor.setName("Supervisor" + id);
        supervisor.setEmail("supervisor" + id + "@test.com");
        supervisor.setHashedPassword("dummy");
        supervisorRepo.save(supervisor);

        department = new Department();
        department.setName("Dept" + id);
        department.setCoordinator(supervisor);
        departmentRepo.save(department);
    }

    private Student createStudent() {
        long id = counter.incrementAndGet();
        Student s = new Student();
        s.setName("Student" + id);
        s.setEmail("student" + id + "@test.com");
        s.setAcademicId(id);
        s.setHashedPassword("dummy");
        return studentRepo.save(s);
    }

    private Course createCourse(int capacity) {
        long id = counter.incrementAndGet();
        Course c = new Course();
        c.setCourseCode("T" + id);
        c.setName("Course" + id);
        c.setCredits(3);
        c.setCapacity(capacity);
        c.setDepartment(department);
        return courseRepo.save(c);
    }

    @Test
    void enrollSuccess() {
        Student student = createStudent();
        Course course = createCourse(50);

        ApiResponse<String> response = studentService.enrollInCourse(student.getId(), course.getId());

        assertThat(response.getStatusCode()).isEqualTo(200);
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(1);
    }

    @Test
    void duplicateEnrollmentRejected() {
        Student student = createStudent();
        Course course = createCourse(50);

        studentService.enrollInCourse(student.getId(), course.getId());
        ApiResponse<String> second = studentService.enrollInCourse(student.getId(), course.getId());

        assertThat(second.getStatusCode()).isEqualTo(409);
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(1);
    }

    @Test
    void capacityEnforced() {
        Course course = createCourse(2);
        Student s1 = createStudent();
        Student s2 = createStudent();
        Student s3 = createStudent();

        assertThat(studentService.enrollInCourse(s1.getId(), course.getId()).getStatusCode()).isEqualTo(200);
        assertThat(studentService.enrollInCourse(s2.getId(), course.getId()).getStatusCode()).isEqualTo(200);

        ApiResponse<String> rejected = studentService.enrollInCourse(s3.getId(), course.getId());
        assertThat(rejected.getStatusCode()).isEqualTo(409);
        assertThat(rejected.getMessage()).containsIgnoringCase("capacity");
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(2);
    }

    @Test
    void concurrentDuplicateEnrollmentPrevented() throws Exception {
        Student student = createStudent();
        Course course = createCourse(50);

        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch go = new CountDownLatch(1);

        List<Future<ApiResponse<String>>> futures = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                go.await();
                return studentService.enrollInCourse(student.getId(), course.getId());
            }));
        }

        ready.await();
        go.countDown();

        long successCount = 0;
        for (Future<ApiResponse<String>> f : futures) {
            if (f.get().getStatusCode() == 200) successCount++;
        }
        executor.shutdown();

        assertThat(successCount).isEqualTo(1);
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(1);
    }

    @Test
    void concurrentCapacityEnforced() throws Exception {
        Course course = createCourse(3);

        List<Student> students = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            students.add(createStudent());
        }

        ExecutorService executor = Executors.newFixedThreadPool(students.size());
        CountDownLatch ready = new CountDownLatch(students.size());
        CountDownLatch go = new CountDownLatch(1);

        List<Future<ApiResponse<String>>> futures = new ArrayList<>();
        for (Student s : students) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                go.await();
                return studentService.enrollInCourse(s.getId(), course.getId());
            }));
        }

        ready.await();
        go.countDown();

        long successCount = 0;
        for (Future<ApiResponse<String>> f : futures) {
            if (f.get().getStatusCode() == 200) successCount++;
        }
        executor.shutdown();

        assertThat(successCount).isEqualTo(3);
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(3);
    }

    @Test
    void unenrollStillWorks() {
        Student student = createStudent();
        Course course = createCourse(50);

        studentService.enrollInCourse(student.getId(), course.getId());
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(1);

        ApiResponse<String> response = studentService.unenrollFromCourse(student.getId(), course.getId());
        assertThat(response.getStatusCode()).isEqualTo(200);
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(0);
    }

    @Test
    void reenrollAfterUnenroll() {
        Student student = createStudent();
        Course course = createCourse(50);

        studentService.enrollInCourse(student.getId(), course.getId());
        studentService.unenrollFromCourse(student.getId(), course.getId());

        ApiResponse<String> response = studentService.enrollInCourse(student.getId(), course.getId());
        assertThat(response.getStatusCode()).isEqualTo(200);
        assertThat(enrollmentRepo.countByCourse(course)).isEqualTo(1);
    }
}
