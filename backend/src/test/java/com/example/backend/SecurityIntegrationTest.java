package com.example.backend;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests that verify the role-based access control (RBAC)
 * rules are actually enforced at both the URL and method level.
 *
 * Covers three dimensions:
 *  1. Public endpoints remain accessible without authentication.
 *  2. Protected endpoints reject unauthenticated requests (401).
 *  3. Method-level @PreAuthorize rejects users lacking the required role (403).
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    /** Helper: asserts that the response status is NOT 401 and NOT 403. */
    private static ResultMatcher notAuthBlocked() {
        return result -> {
            int status = result.getResponse().getStatus();
            assertNotEquals(401, status, "Expected endpoint to be accessible without auth, but got 401");
            assertNotEquals(403, status, "Expected endpoint to be accessible, but got 403");
        };
    }

    /** Check whether any cause in the exception chain is an AccessDeniedException. */
    private static boolean hasAccessDeniedCause(Throwable t) {
        Throwable current = t;
        while (current != null) {
            if (current instanceof AccessDeniedException) return true;
            current = current.getCause();
        }
        return false;
    }

    // ─────────────────────────────────────────────
    //  1. PUBLIC ENDPOINTS — must stay open
    // ─────────────────────────────────────────────
    @Nested
    @DisplayName("Public endpoints remain accessible without authentication")
    class PublicEndpoints {

        @Test
        @DisplayName("POST /auth/login is open")
        void loginIsOpen() throws Exception {
            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"x@y.com\",\"password\":\"wrong\",\"role\":\"student\"}"))
                    .andExpect(status().isOk()); // returns 401 body, but HTTP 200
        }

        @Test
        @DisplayName("POST /students (self-registration) is open")
        void studentSelfRegistrationIsOpen() throws Exception {
            mockMvc.perform(post("/students")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Test\",\"email\":\"new@university.edu\"," +
                                    "\"password\":\"password123\",\"academicId\":999999}"))
                    .andExpect(notAuthBlocked());
        }

        @Test
        @DisplayName("GET /departments is open")
        void departmentsAreOpen() throws Exception {
            mockMvc.perform(get("/departments"))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("GET /departments/1 is open")
        void departmentByIdIsOpen() throws Exception {
            mockMvc.perform(get("/departments/1"))
                    .andExpect(notAuthBlocked());
        }

        @Test
        @DisplayName("POST /api/doctors/register is open")
        void doctorRegistrationIsOpen() throws Exception {
            mockMvc.perform(post("/api/doctors/register")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"New Doc\",\"email\":\"newdoc@university.edu\"," +
                                    "\"password\":\"password123\"}"))
                    .andExpect(notAuthBlocked());
        }

        @Test
        @DisplayName("GET /api/doctors/check-email/{email} is open")
        void checkEmailIsOpen() throws Exception {
            mockMvc.perform(get("/api/doctors/check-email/test@university.edu"))
                    .andExpect(status().isOk());
        }
    }

    // ─────────────────────────────────────────────
    //  2. UNAUTHENTICATED ACCESS — must be rejected
    // ─────────────────────────────────────────────
    @Nested
    @DisplayName("Protected endpoints reject unauthenticated requests")
    class UnauthenticatedAccess {

        @Test
        @DisplayName("GET /students requires authentication")
        void studentsRequireAuth() throws Exception {
            mockMvc.perform(get("/students"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /api/courses requires authentication")
        void coursesRequireAuth() throws Exception {
            mockMvc.perform(get("/api/courses"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /api/doctors requires authentication")
        void doctorsRequireAuth() throws Exception {
            mockMvc.perform(get("/api/doctors"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /supervisors requires authentication")
        void supervisorsRequireAuth() throws Exception {
            mockMvc.perform(get("/supervisors"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /teaching-assistants requires authentication")
        void teachingAssistantsRequireAuth() throws Exception {
            mockMvc.perform(get("/teaching-assistants"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /api/schedule requires authentication")
        void scheduleRequiresAuth() throws Exception {
            mockMvc.perform(get("/api/schedule"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /api/grades/student/1 requires authentication")
        void gradesRequireAuth() throws Exception {
            mockMvc.perform(get("/api/grades/student/1"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /api/assignments/1 requires authentication")
        void assignmentsRequireAuth() throws Exception {
            mockMvc.perform(get("/api/assignments/1"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /api/materials/1 requires authentication")
        void materialsRequireAuth() throws Exception {
            mockMvc.perform(get("/api/materials/1"))
                    .andExpect(status().isUnauthorized());
        }
    }

    // ─────────────────────────────────────────────
    //  3. ROLE ENFORCEMENT — @PreAuthorize must work
    // ─────────────────────────────────────────────
    @Nested
    @DisplayName("Student role restrictions")
    class StudentRoleTests {

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CAN list courses (isAuthenticated)")
        void studentCanListCourses() throws Exception {
            mockMvc.perform(get("/api/courses"))
                    .andExpect(status().isOk());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CAN list doctors (isAuthenticated)")
        void studentCanListDoctors() throws Exception {
            mockMvc.perform(get("/api/doctors"))
                    .andExpect(status().isOk());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT create a course (DOCTOR/SUPERVISOR only)")
        void studentCannotCreateCourse() throws Exception {
            mockMvc.perform(post("/api/courses")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"courseCode\":\"TEST101\",\"name\":\"Test\",\"credits\":3,\"semester\":\"Fall 2025\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT delete a course (SUPERVISOR only)")
        void studentCannotDeleteCourse() throws Exception {
            mockMvc.perform(delete("/api/courses/1").with(csrf()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT create a doctor (SUPERVISOR only)")
        void studentCannotCreateDoctor() throws Exception {
            mockMvc.perform(post("/api/doctors")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"X\",\"email\":\"x@y.com\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT delete a doctor (SUPERVISOR only)")
        void studentCannotDeleteDoctor() throws Exception {
            mockMvc.perform(delete("/api/doctors/1").with(csrf()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT create a supervisor (SUPERVISOR only)")
        void studentCannotCreateSupervisor() throws Exception {
            mockMvc.perform(post("/supervisors")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"X\",\"email\":\"x@y.com\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT access system performance metrics (SUPERVISOR only)")
        void studentCannotAccessMetrics() throws Exception {
            mockMvc.perform(get("/supervisors/performance/metrics"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT create a TA (SUPERVISOR only)")
        void studentCannotCreateTA() throws Exception {
            mockMvc.perform(post("/teaching-assistants")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"X\",\"email\":\"x@y.com\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT delete a TA (SUPERVISOR only)")
        void studentCannotDeleteTA() throws Exception {
            mockMvc.perform(delete("/teaching-assistants/1").with(csrf()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT generate timetable (DOCTOR/SUPERVISOR only)")
        void studentCannotGenerateTimetable() throws Exception {
            mockMvc.perform(post("/api/schedule/generate")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"semester\":\"Fall 2025\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT delete a student (DOCTOR/SUPERVISOR only)")
        void studentCannotDeleteStudent() throws Exception {
            mockMvc.perform(delete("/students/1").with(csrf()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT update a student (DOCTOR/SUPERVISOR only)")
        void studentCannotUpdateStudent() throws Exception {
            mockMvc.perform(put("/students/1")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Hacked\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT create assignment (DOCTOR/SUPERVISOR only)")
        void studentCannotCreateAssignment() throws Exception {
            mockMvc.perform(post("/api/assignments/course/1")
                            .with(csrf())
                            .param("title", "Hack")
                            .param("dueDate", "2025-12-31")
                            .param("maxScore", "100"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT update material (DOCTOR/SUPERVISOR only)")
        void studentCannotUpdateMaterial() throws Exception {
            mockMvc.perform(put("/api/materials/1")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"Hacked\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT update submission status (DOCTOR only)")
        void studentCannotUpdateSubmissionStatus() throws Exception {
            mockMvc.perform(put("/api/submissions/status/1")
                            .with(csrf())
                            .param("status", "graded"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("Student CANNOT grade a submission (DOCTOR/SUPERVISOR only)")
        void studentCannotGradeSubmission() throws Exception {
            mockMvc.perform(put("/api/grades/submission/1")
                            .with(csrf())
                            .param("grade", "A"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    @DisplayName("Doctor role restrictions")
    class DoctorRoleTests {

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("Doctor CAN list courses")
        void doctorCanListCourses() throws Exception {
            mockMvc.perform(get("/api/courses"))
                    .andExpect(status().isOk());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("Doctor CAN list students")
        void doctorCanListStudents() throws Exception {
            mockMvc.perform(get("/students"))
                    .andExpect(status().isOk());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("Doctor CAN create a course (not blocked by RBAC)")
        void doctorCanCreateCourse() throws Exception {
            try {
                mockMvc.perform(post("/api/courses")
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"courseCode\":\"TEST999\",\"name\":\"Test Course\",\"credits\":3,\"semester\":\"Fall 2025\"}"))
                        .andExpect(result -> {
                            int status = result.getResponse().getStatus();
                            assertNotEquals(403, status, "Doctor should not be blocked by RBAC");
                            assertNotEquals(401, status, "Doctor should be authenticated");
                        });
            } catch (Exception e) {
                // Internal errors (DB constraints, etc.) are OK — we only care that
                // the request was NOT rejected by Spring Security.
                if (hasAccessDeniedCause(e)) {
                    throw new AssertionError("Doctor was blocked by RBAC when creating a course", e);
                }
            }
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("Doctor CANNOT delete a course (SUPERVISOR only)")
        void doctorCannotDeleteCourse() throws Exception {
            mockMvc.perform(delete("/api/courses/1").with(csrf()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("Doctor CANNOT create a doctor (SUPERVISOR only)")
        void doctorCannotCreateDoctor() throws Exception {
            mockMvc.perform(post("/api/doctors")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"X\",\"email\":\"x@y.com\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("Doctor CANNOT delete a doctor (SUPERVISOR only)")
        void doctorCannotDeleteDoctor() throws Exception {
            mockMvc.perform(delete("/api/doctors/1").with(csrf()))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("Doctor CANNOT create a supervisor (SUPERVISOR only)")
        void doctorCannotCreateSupervisor() throws Exception {
            mockMvc.perform(post("/supervisors")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"X\",\"email\":\"x@y.com\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("Doctor CANNOT access performance metrics (SUPERVISOR only)")
        void doctorCannotAccessMetrics() throws Exception {
            mockMvc.perform(get("/supervisors/performance/metrics"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("Doctor CANNOT access dashboard stats (SUPERVISOR only)")
        void doctorCannotAccessDashboardStats() throws Exception {
            mockMvc.perform(get("/supervisors/stats"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("Doctor CAN view assignment submissions")
        void doctorCanViewSubmissions() throws Exception {
            mockMvc.perform(get("/api/submissions/assignment/1"))
                    .andExpect(result -> {
                        int status = result.getResponse().getStatus();
                        assertNotEquals(403, status, "Doctor should be allowed to view submissions");
                    });
        }
    }

    @Nested
    @DisplayName("Supervisor role — full admin access")
    class SupervisorRoleTests {

        @Test
        @WithMockUser(roles = "SUPERVISOR")
        @DisplayName("Supervisor CAN delete a course")
        void supervisorCanDeleteCourse() throws Exception {
            mockMvc.perform(delete("/api/courses/1").with(csrf()))
                    .andExpect(notAuthBlocked());
        }

        @Test
        @WithMockUser(roles = "SUPERVISOR")
        @DisplayName("Supervisor CAN delete a doctor")
        void supervisorCanDeleteDoctor() throws Exception {
            mockMvc.perform(delete("/api/doctors/1").with(csrf()))
                    .andExpect(notAuthBlocked());
        }

        @Test
        @WithMockUser(roles = "SUPERVISOR")
        @DisplayName("Supervisor CAN access performance metrics")
        void supervisorCanAccessMetrics() throws Exception {
            mockMvc.perform(get("/supervisors/performance/metrics"))
                    .andExpect(status().isOk());
        }

        @Test
        @WithMockUser(roles = "SUPERVISOR")
        @DisplayName("Supervisor CAN access dashboard stats")
        void supervisorCanAccessStats() throws Exception {
            mockMvc.perform(get("/supervisors/stats"))
                    .andExpect(status().isOk());
        }

        @Test
        @WithMockUser(roles = "SUPERVISOR")
        @DisplayName("Supervisor CAN delete a TA (not blocked by RBAC)")
        void supervisorCanDeleteTA() throws Exception {
            try {
                mockMvc.perform(delete("/teaching-assistants/1").with(csrf()))
                        .andExpect(result -> {
                            int status = result.getResponse().getStatus();
                            assertNotEquals(403, status, "Supervisor should not be blocked by RBAC");
                            assertNotEquals(401, status, "Supervisor should be authenticated");
                        });
            } catch (Exception e) {
                // Internal errors (FK constraints, etc.) are OK — we only care that
                // the request was NOT rejected by Spring Security.
                if (hasAccessDeniedCause(e)) {
                    throw new AssertionError("Supervisor was blocked by RBAC when deleting a TA", e);
                }
            }
        }

        @Test
        @WithMockUser(roles = "SUPERVISOR")
        @DisplayName("Supervisor CAN list all students")
        void supervisorCanListStudents() throws Exception {
            mockMvc.perform(get("/students"))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("TA role restrictions")
    class TARoleTests {

        @Test
        @WithMockUser(roles = "TA")
        @DisplayName("TA CAN list courses (isAuthenticated)")
        void taCanListCourses() throws Exception {
            mockMvc.perform(get("/api/courses"))
                    .andExpect(status().isOk());
        }

        @Test
        @WithMockUser(roles = "TA")
        @DisplayName("TA CANNOT create a course (DOCTOR/SUPERVISOR only)")
        void taCannotCreateCourse() throws Exception {
            mockMvc.perform(post("/api/courses")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"courseCode\":\"TEST888\",\"name\":\"TA Course\",\"credits\":3,\"semester\":\"Fall 2025\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "TA")
        @DisplayName("TA CANNOT create an assignment (DOCTOR/SUPERVISOR only)")
        void taCannotCreateAssignment() throws Exception {
            mockMvc.perform(post("/api/assignments/course/1")
                            .with(csrf())
                            .param("title", "TA Hack")
                            .param("dueDate", "2025-12-31")
                            .param("maxScore", "100"))
                    .andExpect(status().isForbidden());
        }
    }
}
