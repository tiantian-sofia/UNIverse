package com.example.backend.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Page<DoctorDTO>>> getAllDoctors(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size);
        ApiResponse<Page<DoctorDTO>> response = doctorService.getAllDoctors(pageable);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<DoctorDTO>> getDoctorById(@PathVariable Long id) {
        ApiResponse<DoctorDTO> response = doctorService.getDoctorById(id);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping("/email/{email}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<DoctorDTO>> getDoctorByEmail(@PathVariable String email) {
        ApiResponse<DoctorDTO> response = doctorService.getDoctorByEmail(email);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    // Check if email is available (not registered)
    @GetMapping("/check-email/{email}")
    public ResponseEntity<Boolean> checkEmailAvailability(@PathVariable String email) {
        boolean isAvailable = doctorService.isEmailAvailable(email);
        return ResponseEntity.ok(isAvailable);
    }


    @PostMapping
    @PreAuthorize("hasRole('SUPERVISOR')")
    public ResponseEntity<ApiResponse<DoctorDTO>> createDoctor(@RequestBody DoctorDTO doctorDTO) {
        ApiResponse<DoctorDTO> response = doctorService.registerDoctor(doctorDTO);
        return new ResponseEntity<>(response, HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPERVISOR')")
    public ResponseEntity<ApiResponse<DoctorDTO>> updateDoctor(
            @PathVariable Long id,
            @RequestBody DoctorDTO doctorDTO) {
        ApiResponse<DoctorDTO> response = doctorService.updateDoctor(id, doctorDTO);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPERVISOR')")
    public ResponseEntity<ApiResponse<Void>> deleteDoctor(@PathVariable Long id) {
        ApiResponse<Void> response = doctorService.deleteDoctor(id);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping("/{id}/courses")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<List<CourseDTO>>> getDoctorCourses(@PathVariable Long id) {
        ApiResponse<List<CourseDTO>> response = doctorService.getDoctorCourses(id);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @PostMapping("/{id}/courses/{courseId}")
    @PreAuthorize("hasRole('SUPERVISOR')")
    public ResponseEntity<ApiResponse<String>> assignCourseToDDoctor(
            @PathVariable Long id,
            @PathVariable Long courseId) {
        ApiResponse<String> response = doctorService.assignCourseToDOctor(id, courseId);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }
}
