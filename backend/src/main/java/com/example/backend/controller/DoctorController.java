package com.example.backend.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.backend.dto.CourseDTO;
import com.example.backend.dto.DoctorDTO;
import com.example.backend.dto.DoctorRegistrationDTO;
import com.example.backend.dto.response.ApiResponse;
import com.example.backend.service.DoctorService;

@RestController
@RequestMapping("/api/doctors")
public class DoctorController {

    @Autowired
    private DoctorService doctorService;

    // Registration endpoint
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<DoctorDTO>> registerDoctor(@RequestBody DoctorRegistrationDTO dto) {
        ApiResponse<DoctorDTO> response = doctorService.registerNewDoctor(dto);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<DoctorDTO>>> getAllDoctors(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size);
        ApiResponse<Page<DoctorDTO>> response = doctorService.getAllDoctors(pageable);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<DoctorDTO>> getDoctorById(@PathVariable Long id) {
        ApiResponse<DoctorDTO> response = doctorService.getDoctorById(id);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/email/{email}")
    public ResponseEntity<ApiResponse<DoctorDTO>> getDoctorByEmail(@PathVariable String email) {
        ApiResponse<DoctorDTO> response = doctorService.getDoctorByEmail(email);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    // Check if email is available (not registered)
    @GetMapping("/check-email/{email}")
    public ResponseEntity<Boolean> checkEmailAvailability(@PathVariable String email) {
        boolean isAvailable = doctorService.isEmailAvailable(email);
        return ResponseEntity.ok(isAvailable);
    }


    @PostMapping
    public ResponseEntity<ApiResponse<DoctorDTO>> createDoctor(@RequestBody DoctorDTO doctorDTO) {
        ApiResponse<DoctorDTO> response = doctorService.registerDoctor(doctorDTO);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<DoctorDTO>> updateDoctor(
            @PathVariable Long id,
            @RequestBody DoctorDTO doctorDTO) {
        ApiResponse<DoctorDTO> response = doctorService.updateDoctor(id, doctorDTO);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteDoctor(@PathVariable Long id) {
        ApiResponse<Void> response = doctorService.deleteDoctor(id);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @GetMapping("/{id}/courses")
    public ResponseEntity<ApiResponse<List<CourseDTO>>> getDoctorCourses(@PathVariable Long id) {
        ApiResponse<List<CourseDTO>> response = doctorService.getDoctorCourses(id);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }

    @PostMapping("/{id}/courses/{courseId}")
    public ResponseEntity<ApiResponse<String>> assignCourseToDDoctor(
            @PathVariable Long id,
            @PathVariable Long courseId) {
        ApiResponse<String> response = doctorService.assignCourseToDOctor(id, courseId);
        return ResponseEntity.status(response.getStatusCode()).body(response);
    }
}
