package com.example.backend.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityAccessControlTest {

    @Autowired
    private MockMvc mockMvc;

    // Helper: assert the response is NOT a security rejection (401 or 403)
    private static org.springframework.test.web.servlet.ResultMatcher notSecurityRejected() {
        return result -> {
            int s = result.getResponse().getStatus();
            assertNotEquals(401, s, "Expected access to be allowed, but got 401 Unauthorized");
            assertNotEquals(403, s, "Expected access to be allowed, but got 403 Forbidden");
        };
    }

    // ───────────────────────────────────────────────
    // Open endpoints — must remain accessible without auth
    // ───────────────────────────────────────────────

    @Nested
    @DisplayName("Open endpoints (no auth required)")
    class OpenEndpoints {

        @Test
        @DisplayName("POST /auth/login is accessible without authentication")
        void loginEndpointIsOpen() throws Exception {
            mockMvc.perform(post("/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"test@test.com\",\"password\":\"pass\",\"role\":\"student\"}"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @DisplayName("POST /students (self-registration) is accessible without authentication")
        void studentRegistrationIsOpen() throws Exception {
            mockMvc.perform(post("/students")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Test\",\"email\":\"newstudent@test.com\",\"password\":\"password123\"}"))
                    .andExpect(notSecurityRejected());
        }
    }

    // ───────────────────────────────────────────────
    // Unauthenticated access to protected endpoints
    // ───────────────────────────────────────────────

    @Nested
    @DisplayName("Unauthenticated requests to protected endpoints")
    class UnauthenticatedAccess {

        @Test
        @DisplayName("GET /api/grades/student/1 requires authentication")
        void gradesRequireAuth() throws Exception {
            mockMvc.perform(get("/api/grades/student/1"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /api/submissions/1 requires authentication")
        void submissionsRequireAuth() throws Exception {
            mockMvc.perform(get("/api/submissions/1"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /api/materials/1 requires authentication")
        void materialsRequireAuth() throws Exception {
            mockMvc.perform(get("/api/materials/1"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /api/assignments/1 requires authentication")
        void assignmentsRequireAuth() throws Exception {
            mockMvc.perform(get("/api/assignments/1"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("GET /students/1/courses requires authentication")
        void studentCoursesRequireAuth() throws Exception {
            mockMvc.perform(get("/students/1/courses"))
                    .andExpect(status().isUnauthorized());
        }
    }

    // ───────────────────────────────────────────────
    // GradeController role enforcement
    // ───────────────────────────────────────────────

    @Nested
    @DisplayName("GradeController role-based access")
    class GradeControllerAccess {

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT can read grades")
        void studentCanReadGrades() throws Exception {
            mockMvc.perform(get("/api/grades/student/1"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("DOCTOR can read grades")
        void doctorCanReadGrades() throws Exception {
            mockMvc.perform(get("/api/grades/student/1"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "SUPERVISOR")
        @DisplayName("SUPERVISOR can read grades")
        void supervisorCanReadGrades() throws Exception {
            mockMvc.perform(get("/api/grades/student/1"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "TA")
        @DisplayName("TA cannot read grades")
        void taCannotReadGrades() throws Exception {
            mockMvc.perform(get("/api/grades/student/1"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("DOCTOR can update grades")
        void doctorCanUpdateGrades() throws Exception {
            mockMvc.perform(put("/api/grades/submission/1")
                            .param("grade", "A")
                            .param("feedback", "Good"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT cannot update grades")
        void studentCannotUpdateGrades() throws Exception {
            mockMvc.perform(put("/api/grades/submission/1")
                            .param("grade", "A")
                            .param("feedback", "Good"))
                    .andExpect(status().isForbidden());
        }
    }

    // ───────────────────────────────────────────────
    // SubmissionController role enforcement
    // ───────────────────────────────────────────────

    @Nested
    @DisplayName("SubmissionController role-based access")
    class SubmissionControllerAccess {

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT can view own submissions")
        void studentCanViewSubmissions() throws Exception {
            mockMvc.perform(get("/api/submissions/student/1"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("DOCTOR can view assignment submissions")
        void doctorCanViewAssignmentSubmissions() throws Exception {
            mockMvc.perform(get("/api/submissions/assignment/1"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT cannot view all assignment submissions")
        void studentCannotViewAssignmentSubmissions() throws Exception {
            mockMvc.perform(get("/api/submissions/assignment/1"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("DOCTOR can update submission status")
        void doctorCanUpdateSubmissionStatus() throws Exception {
            mockMvc.perform(put("/api/submissions/status/1")
                            .param("status", "GRADED"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "SUPERVISOR")
        @DisplayName("SUPERVISOR cannot update submission status (DOCTOR-only)")
        void supervisorCannotUpdateSubmissionStatus() throws Exception {
            mockMvc.perform(put("/api/submissions/status/1")
                            .param("status", "GRADED"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT cannot update submission status")
        void studentCannotUpdateSubmissionStatus() throws Exception {
            mockMvc.perform(put("/api/submissions/status/1")
                            .param("status", "GRADED"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("DOCTOR can grade submissions")
        void doctorCanGradeSubmissions() throws Exception {
            mockMvc.perform(put("/api/submissions/grade/1")
                            .param("status", "GRADED")
                            .param("grade", "95"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT cannot grade submissions")
        void studentCannotGradeSubmissions() throws Exception {
            mockMvc.perform(put("/api/submissions/grade/1")
                            .param("status", "GRADED")
                            .param("grade", "95"))
                    .andExpect(status().isForbidden());
        }
    }

    // ───────────────────────────────────────────────
    // MaterialController role enforcement
    // ───────────────────────────────────────────────

    @Nested
    @DisplayName("MaterialController role-based access")
    class MaterialControllerAccess {

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT can view materials")
        void studentCanViewMaterial() throws Exception {
            mockMvc.perform(get("/api/materials/1"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("DOCTOR can list all materials")
        void doctorCanListMaterials() throws Exception {
            mockMvc.perform(get("/api/materials"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT cannot list all materials (DOCTOR/SUPERVISOR only)")
        void studentCannotListAllMaterials() throws Exception {
            mockMvc.perform(get("/api/materials"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT cannot delete materials")
        void studentCannotDeleteMaterial() throws Exception {
            mockMvc.perform(delete("/api/materials/1"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("DOCTOR can delete materials")
        void doctorCanDeleteMaterial() throws Exception {
            mockMvc.perform(delete("/api/materials/1"))
                    .andExpect(notSecurityRejected());
        }
    }

    // ───────────────────────────────────────────────
    // AssignmentController role enforcement
    // ───────────────────────────────────────────────

    @Nested
    @DisplayName("AssignmentController role-based access")
    class AssignmentControllerAccess {

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT can view assignments")
        void studentCanViewAssignment() throws Exception {
            mockMvc.perform(get("/api/assignments/1"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("DOCTOR can list all assignments")
        void doctorCanListAssignments() throws Exception {
            mockMvc.perform(get("/api/assignments"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT cannot list all assignments (DOCTOR/SUPERVISOR only)")
        void studentCannotListAllAssignments() throws Exception {
            mockMvc.perform(get("/api/assignments"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT cannot delete assignments")
        void studentCannotDeleteAssignment() throws Exception {
            mockMvc.perform(delete("/api/assignments/1"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "SUPERVISOR")
        @DisplayName("SUPERVISOR can delete assignments")
        void supervisorCanDeleteAssignment() throws Exception {
            mockMvc.perform(delete("/api/assignments/1"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "TA")
        @DisplayName("TA cannot manage assignments")
        void taCannotManageAssignments() throws Exception {
            mockMvc.perform(delete("/api/assignments/1"))
                    .andExpect(status().isForbidden());
        }
    }

    // ───────────────────────────────────────────────
    // StudentController role enforcement
    // ───────────────────────────────────────────────

    @Nested
    @DisplayName("StudentController role-based access")
    class StudentControllerAccess {

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT can view own courses")
        void studentCanViewCourses() throws Exception {
            mockMvc.perform(get("/students/1/courses"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "DOCTOR")
        @DisplayName("DOCTOR can view student courses")
        void doctorCanViewStudentCourses() throws Exception {
            mockMvc.perform(get("/students/1/courses"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "TA")
        @DisplayName("TA cannot view student courses")
        void taCannotViewStudentCourses() throws Exception {
            mockMvc.perform(get("/students/1/courses"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT can view own grades via StudentController")
        void studentCanViewGrades() throws Exception {
            mockMvc.perform(get("/students/1/grades"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "TA")
        @DisplayName("TA cannot view student grades")
        void taCannotViewStudentGrades() throws Exception {
            mockMvc.perform(get("/students/1/grades"))
                    .andExpect(status().isForbidden());
        }

        @Test
        @WithMockUser(roles = "STUDENT")
        @DisplayName("STUDENT can enroll in courses")
        void studentCanEnroll() throws Exception {
            mockMvc.perform(post("/students/1/enroll/1"))
                    .andExpect(notSecurityRejected());
        }

        @Test
        @WithMockUser(roles = "TA")
        @DisplayName("TA cannot enroll students")
        void taCannotEnroll() throws Exception {
            mockMvc.perform(post("/students/1/enroll/1"))
                    .andExpect(status().isForbidden());
        }
    }
}
