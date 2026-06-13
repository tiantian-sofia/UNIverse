package com.example.backend.exception;

import com.example.backend.dto.response.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link GlobalExceptionHandler}.
 * Pure unit tests — no Spring context required.
 */
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
    }

    // ── 404 Resource Not Found ──────────────────────────────────────────

    @Test
    @DisplayName("ResourceNotFoundException → 404 with correct message")
    void handleResourceNotFound_Returns404() {
        ResourceNotFoundException ex = new ResourceNotFoundException("Course", 42L);

        ResponseEntity<ApiResponse<Void>> result = handler.handleResourceNotFound(ex);

        assertEquals(HttpStatus.NOT_FOUND, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals(404, result.getBody().getStatusCode());
        assertTrue(result.getBody().getMessage().contains("Course"));
        assertTrue(result.getBody().getMessage().contains("42"));
        assertNull(result.getBody().getData());
        assertNotNull(result.getBody().getTimestamp());
    }

    @Test
    @DisplayName("ResourceNotFoundException with custom message → 404")
    void handleResourceNotFound_CustomMessage_Returns404() {
        ResourceNotFoundException ex = new ResourceNotFoundException("Enrollment not found");

        ResponseEntity<ApiResponse<Void>> result = handler.handleResourceNotFound(ex);

        assertEquals(HttpStatus.NOT_FOUND, result.getStatusCode());
        assertEquals(404, result.getBody().getStatusCode());
        assertEquals("Enrollment not found", result.getBody().getMessage());
    }

    // ── 400 Invalid Request ─────────────────────────────────────────────

    @Test
    @DisplayName("InvalidRequestException → 400 with field info")
    void handleInvalidRequest_Returns400() {
        InvalidRequestException ex = new InvalidRequestException("grade", "must be between 0 and 100");

        ResponseEntity<ApiResponse<Void>> result = handler.handleInvalidRequest(ex);

        assertEquals(HttpStatus.BAD_REQUEST, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals(400, result.getBody().getStatusCode());
        assertTrue(result.getBody().getMessage().contains("grade"));
        assertNull(result.getBody().getData());
    }

    @Test
    @DisplayName("InvalidRequestException without field → 400")
    void handleInvalidRequest_NoField_Returns400() {
        InvalidRequestException ex = new InvalidRequestException("Semester must not be empty");

        ResponseEntity<ApiResponse<Void>> result = handler.handleInvalidRequest(ex);

        assertEquals(HttpStatus.BAD_REQUEST, result.getStatusCode());
        assertEquals("Semester must not be empty", result.getBody().getMessage());
    }

    // ── 409 Duplicate Resource ──────────────────────────────────────────

    @Test
    @DisplayName("DuplicateResourceException → 409")
    void handleDuplicateResource_Returns409() {
        DuplicateResourceException ex = new DuplicateResourceException("Student", "email", "john@test.com");

        ResponseEntity<ApiResponse<Void>> result = handler.handleDuplicateResource(ex);

        assertEquals(HttpStatus.CONFLICT, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals(409, result.getBody().getStatusCode());
        assertTrue(result.getBody().getMessage().contains("Student"));
        assertTrue(result.getBody().getMessage().contains("email"));
        assertTrue(result.getBody().getMessage().contains("john@test.com"));
    }

    // ── 400 Business Exception ──────────────────────────────────────────

    @Test
    @DisplayName("BusinessException with default status → 400")
    void handleBusinessException_DefaultStatus_Returns400() {
        BusinessException ex = new BusinessException("Cannot delete active course");

        ResponseEntity<ApiResponse<Void>> result = handler.handleBusinessException(ex);

        assertEquals(HttpStatus.BAD_REQUEST, result.getStatusCode());
        assertEquals(400, result.getBody().getStatusCode());
        assertEquals("Cannot delete active course", result.getBody().getMessage());
    }

    @Test
    @DisplayName("BusinessException with custom status → uses that status")
    void handleBusinessException_CustomStatus_ReturnsCustomStatus() {
        BusinessException ex = new BusinessException("Service temporarily unavailable", 503);

        ResponseEntity<ApiResponse<Void>> result = handler.handleBusinessException(ex);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, result.getStatusCode());
        assertEquals(503, result.getBody().getStatusCode());
    }

    // ── 400 Validation Errors ───────────────────────────────────────────

    @Test
    @DisplayName("MethodArgumentNotValidException → 400 with field errors")
    void handleValidationErrors_Returns400() {
        MethodArgumentNotValidException ex = mock(MethodArgumentNotValidException.class);
        BindingResult bindingResult = mock(BindingResult.class);

        FieldError fieldError1 = new FieldError("obj", "title", "must not be blank");
        FieldError fieldError2 = new FieldError("obj", "dueDate", "must not be null");
        when(ex.getBindingResult()).thenReturn(bindingResult);
        when(bindingResult.getFieldErrors()).thenReturn(List.of(fieldError1, fieldError2));

        ResponseEntity<ApiResponse<Void>> result = handler.handleValidationErrors(ex);

        assertEquals(HttpStatus.BAD_REQUEST, result.getStatusCode());
        assertEquals(400, result.getBody().getStatusCode());
        assertTrue(result.getBody().getMessage().contains("title"));
        assertTrue(result.getBody().getMessage().contains("dueDate"));
    }

    // ── 400 Malformed JSON ──────────────────────────────────────────────

    @Test
    @DisplayName("HttpMessageNotReadableException → 400")
    void handleHttpMessageNotReadable_Returns400() {
        HttpMessageNotReadableException ex = new HttpMessageNotReadableException("JSON parse error");

        ResponseEntity<ApiResponse<Void>> result = handler.handleHttpMessageNotReadable(ex);

        assertEquals(HttpStatus.BAD_REQUEST, result.getStatusCode());
        assertEquals(400, result.getBody().getStatusCode());
        assertEquals("Malformed request body", result.getBody().getMessage());
    }

    // ── 400 Type Mismatch ───────────────────────────────────────────────

    @Test
    @DisplayName("MethodArgumentTypeMismatchException → 400")
    void handleTypeMismatch_Returns400() {
        MethodArgumentTypeMismatchException ex = mock(MethodArgumentTypeMismatchException.class);
        when(ex.getValue()).thenReturn("abc");
        when(ex.getName()).thenReturn("id");

        ResponseEntity<ApiResponse<Void>> result = handler.handleTypeMismatch(ex);

        assertEquals(HttpStatus.BAD_REQUEST, result.getStatusCode());
        assertEquals(400, result.getBody().getStatusCode());
        assertTrue(result.getBody().getMessage().contains("abc"));
        assertTrue(result.getBody().getMessage().contains("id"));
    }

    // ── 400 Number Format ───────────────────────────────────────────────

    @Test
    @DisplayName("NumberFormatException → 400")
    void handleNumberFormatException_Returns400() {
        NumberFormatException ex = new NumberFormatException("For input string: \"abc\"");

        ResponseEntity<ApiResponse<Void>> result = handler.handleNumberFormatException(ex);

        assertEquals(HttpStatus.BAD_REQUEST, result.getStatusCode());
        assertEquals(400, result.getBody().getStatusCode());
        assertTrue(result.getBody().getMessage().contains("abc"));
    }

    // ── 500 Uncaught Exception ──────────────────────────────────────────

    @Test
    @DisplayName("Uncaught Exception → 500 without leaking internal details")
    void handleUncaughtException_Returns500() {
        Exception ex = new RuntimeException("java.sql.SQLException: connection refused");

        ResponseEntity<ApiResponse<Void>> result = handler.handleGenericException(ex);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals(500, result.getBody().getStatusCode());
        // Must NOT expose internal details to the client
        assertFalse(result.getBody().getMessage().contains("connection refused"));
        assertEquals("An unexpected error occurred", result.getBody().getMessage());
        assertNull(result.getBody().getData());
    }

    // ── Response Shape ──────────────────────────────────────────────────

    @Test
    @DisplayName("All error responses have null data and non-null timestamp")
    void allHandlers_ReturnApiResponseWithNullData() {
        // Verify the response shape is consistent across handlers
        ResponseEntity<ApiResponse<Void>> r404 = handler.handleResourceNotFound(
                new ResourceNotFoundException("Test", 1));
        ResponseEntity<ApiResponse<Void>> r400 = handler.handleInvalidRequest(
                new InvalidRequestException("bad"));
        ResponseEntity<ApiResponse<Void>> r500 = handler.handleGenericException(
                new RuntimeException("oops"));

        for (ResponseEntity<ApiResponse<Void>> r : List.of(r404, r400, r500)) {
            assertNotNull(r.getBody(), "Response body should not be null");
            assertNull(r.getBody().getData(), "Error response data should be null");
            assertNotNull(r.getBody().getTimestamp(), "Timestamp should be set");
            assertNotNull(r.getBody().getStatusCode(), "Status code should be set");
        }
    }
}
