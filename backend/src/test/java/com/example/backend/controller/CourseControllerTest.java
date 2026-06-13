package com.example.backend.controller;

import com.example.backend.dto.CourseDTO;
import com.example.backend.dto.response.ApiResponse;
import com.example.backend.exception.GlobalExceptionHandler;
import com.example.backend.service.CourseService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CourseController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class CourseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CourseService courseService;

    // ========== HTTP status code propagation tests ==========

    @Test
    @DisplayName("GET /api/courses/{id} returns 200 when course exists")
    void getCourseById_success_returns200() throws Exception {
        CourseDTO dto = new CourseDTO();
        dto.setId(1L);
        dto.setCourseCode("CS101");
        dto.setCourseTitle("Intro to CS");

        when(courseService.getCourseById(1L))
                .thenReturn(ApiResponse.success(dto));

        mockMvc.perform(get("/api/courses/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("Success"))
                .andExpect(jsonPath("$.data.courseCode").value("CS101"));
    }

    @Test
    @DisplayName("GET /api/courses/{id} returns 404 when course not found")
    void getCourseById_notFound_returns404() throws Exception {
        when(courseService.getCourseById(999L))
                .thenReturn(ApiResponse.notFound("Course not found with ID: 999"));

        mockMvc.perform(get("/api/courses/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.statusCode").value(404))
                .andExpect(jsonPath("$.message").value("Course not found with ID: 999"));
    }

    @Test
    @DisplayName("POST /api/courses returns 201 when course created")
    void createCourse_success_returns201() throws Exception {
        CourseDTO dto = new CourseDTO();
        dto.setId(1L);
        dto.setCourseCode("CS201");
        dto.setCourseTitle("Data Structures");

        when(courseService.createCourse(any(CourseDTO.class)))
                .thenReturn(ApiResponse.created("Course created successfully", dto));

        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseCode\":\"CS201\",\"courseTitle\":\"Data Structures\",\"credits\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusCode").value(201))
                .andExpect(jsonPath("$.data.courseCode").value("CS201"));
    }

    @Test
    @DisplayName("POST /api/courses returns 409 when course code already exists")
    void createCourse_conflict_returns409() throws Exception {
        when(courseService.createCourse(any(CourseDTO.class)))
                .thenReturn(ApiResponse.conflict("Course with this code already exists"));

        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"courseCode\":\"CS101\",\"courseTitle\":\"Duplicate\",\"credits\":3}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.statusCode").value(409))
                .andExpect(jsonPath("$.message").value("Course with this code already exists"));
    }

    @Test
    @DisplayName("GET /api/courses returns 500 when service encounters internal error")
    void getAllCourses_internalError_returns500() throws Exception {
        when(courseService.getAllCourses(any(Pageable.class)))
                .thenReturn(ApiResponse.internalServerError("Error fetching courses: DB connection failed"));

        mockMvc.perform(get("/api/courses"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.statusCode").value(500))
                .andExpect(jsonPath("$.message").value("Error fetching courses: DB connection failed"));
    }

    // ========== GlobalExceptionHandler integration tests ==========

    @Test
    @DisplayName("GET /api/courses/{id} returns 400 when ID is not a number")
    void getCourseById_invalidIdFormat_returns400() throws Exception {
        mockMvc.perform(get("/api/courses/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.statusCode").value(400));
    }

    @Test
    @DisplayName("RuntimeException from service returns 500 via GlobalExceptionHandler")
    void getCourseById_runtimeException_returns500() throws Exception {
        when(courseService.getCourseById(1L))
                .thenThrow(new RuntimeException("Unexpected database error"));

        mockMvc.perform(get("/api/courses/1"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.statusCode").value(500))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("POST /api/courses with malformed JSON returns 400")
    void createCourse_malformedJson_returns400() throws Exception {
        mockMvc.perform(post("/api/courses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.statusCode").value(400))
                .andExpect(jsonPath("$.message").value("Malformed request body"));
    }

    @Test
    @DisplayName("DELETE /api/courses/{id} returns 404 when course not found")
    void deleteCourse_notFound_returns404() throws Exception {
        when(courseService.deleteCourse(999L))
                .thenReturn(ApiResponse.notFound("Course not found with ID: 999"));

        mockMvc.perform(delete("/api/courses/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.statusCode").value(404));
    }

    @Test
    @DisplayName("Success response preserves ApiResponse structure (statusCode, message, data, timestamp)")
    void successResponse_preservesStructure() throws Exception {
        CourseDTO dto = new CourseDTO();
        dto.setId(1L);
        dto.setCourseCode("CS101");

        when(courseService.getCourseById(1L))
                .thenReturn(ApiResponse.success(dto));

        mockMvc.perform(get("/api/courses/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").exists())
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.timestamp").exists());
    }
}
