package com.example.backend.controller;

import com.example.backend.dto.FileUploadResponse;
import com.example.backend.service.FileStorageService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/**
 * Controller for file upload and download operations.
 */
@RestController
@RequestMapping("/api/files")
public class FileController {

    private final FileStorageService fileStorageService;

    public FileController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    /**
     * Upload a single file to a specific category.
     */
    @PostMapping("/upload/{category}")
    public ResponseEntity<FileUploadResponse> uploadFile(
            @PathVariable String category,
            @RequestParam("file") MultipartFile file) {
        String filePath = fileStorageService.storeFile(file, category);
        String contentType = fileStorageService.getContentType(file.getOriginalFilename());

        FileUploadResponse response = FileUploadResponse.success(
                file.getOriginalFilename(),
                filePath,
                contentType,
                file.getSize()
        );

        return ResponseEntity.ok(response);
    }

    /**
     * Upload a submission file for a student assignment.
     */
    @PostMapping("/upload/submission")
    public ResponseEntity<FileUploadResponse> uploadSubmission(
            @RequestParam("file") MultipartFile file,
            @RequestParam("studentId") Long studentId,
            @RequestParam("assignmentId") Long assignmentId) {
        String filePath = fileStorageService.storeSubmission(file, studentId, assignmentId);
        String contentType = fileStorageService.getContentType(file.getOriginalFilename());

        FileUploadResponse response = FileUploadResponse.success(
                file.getOriginalFilename(),
                filePath,
                contentType,
                file.getSize()
        );

        return ResponseEntity.ok(response);
    }

    /**
     * Upload a course material.
     */
    @PostMapping("/upload/material")
    public ResponseEntity<FileUploadResponse> uploadMaterial(
            @RequestParam("file") MultipartFile file,
            @RequestParam("courseId") Long courseId) {
        String filePath = fileStorageService.storeMaterial(file, courseId);
        String contentType = fileStorageService.getContentType(file.getOriginalFilename());

        FileUploadResponse response = FileUploadResponse.success(
                file.getOriginalFilename(),
                filePath,
                contentType,
                file.getSize()
        );

        return ResponseEntity.ok(response);
    }

    /**
     * Upload a post attachment.
     */
    @PostMapping("/upload/attachment")
    public ResponseEntity<FileUploadResponse> uploadAttachment(
            @RequestParam("file") MultipartFile file,
            @RequestParam("postId") Long postId) {
        String filePath = fileStorageService.storeAttachment(file, postId);
        String contentType = fileStorageService.getContentType(file.getOriginalFilename());

        FileUploadResponse response = FileUploadResponse.success(
                file.getOriginalFilename(),
                filePath,
                contentType,
                file.getSize()
        );

        return ResponseEntity.ok(response);
    }

    /**
     * Upload multiple files to a category.
     */
    @PostMapping("/upload/multiple/{category}")
    public ResponseEntity<List<FileUploadResponse>> uploadMultipleFiles(
            @PathVariable String category,
            @RequestParam("files") MultipartFile[] files) {
        List<FileUploadResponse> responses = new ArrayList<>();

        for (MultipartFile file : files) {
            String filePath = fileStorageService.storeFile(file, category);
            String contentType = fileStorageService.getContentType(file.getOriginalFilename());

            responses.add(FileUploadResponse.success(
                    file.getOriginalFilename(),
                    filePath,
                    contentType,
                    file.getSize()
            ));
        }

        return ResponseEntity.ok(responses);
    }

    /**
     * Download a file by its path.
     * Path format: category/filename (e.g., submissions/file.pdf)
     * Optional filename parameter to set the download filename
     */
    @GetMapping("/download/**")
    public ResponseEntity<Resource> downloadFile(
            @RequestParam("path") String filePath,
            @RequestParam(value = "filename", required = false) String filename) {
        Resource resource = fileStorageService.loadFileAsResource(filePath);
        String contentType = fileStorageService.getContentType(filePath);

        // Use provided filename or fall back to resource filename
        String downloadFilename = (filename != null && !filename.isEmpty())
                ? filename
                : resource.getFilename();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + downloadFilename + "\"")
                .body(resource);
    }

    /**
     * Download a resource file from classpath (e.g., from src/main/resources)
     * Path format: Materials/ML/filename.pdf
     */
    @GetMapping("/resources/**")
    public ResponseEntity<Resource> downloadResource(@RequestParam("path") String resourcePath) {
        // Remove leading slash if present
        String cleanPath = resourcePath.startsWith("/") ? resourcePath.substring(1) : resourcePath;

        Resource resource = new ClassPathResource(cleanPath);

        if (!resource.exists() || !resource.isReadable()) {
            return ResponseEntity.notFound().build();
        }

        String contentType = fileStorageService.getContentType(resourcePath);
        String filename = resourcePath.substring(resourcePath.lastIndexOf('/') + 1);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(resource);
    }

    /**
     * View/preview a file inline (for PDFs, images, etc.)
     */
    @GetMapping("/view")
    public ResponseEntity<Resource> viewFile(
            @RequestParam("path") String filePath,
            @RequestParam(value = "filename", required = false) String filename) {
        Resource resource = fileStorageService.loadFileAsResource(filePath);
        String contentType = fileStorageService.getContentType(filePath);

        // Use provided filename or fall back to resource filename
        String viewFilename = (filename != null && !filename.isEmpty())
                ? filename
                : resource.getFilename();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + viewFilename + "\"")
                .body(resource);
    }

    /**
     * View/preview a resource file inline (for PDFs, images, etc. from classpath)
     */
    @GetMapping("/view-resource")
    public ResponseEntity<Resource> viewResource(@RequestParam("path") String resourcePath) {
        // Remove leading slash if present
        String cleanPath = resourcePath.startsWith("/") ? resourcePath.substring(1) : resourcePath;

        Resource resource = new ClassPathResource(cleanPath);

        if (!resource.exists() || !resource.isReadable()) {
            return ResponseEntity.notFound().build();
        }

        String contentType = fileStorageService.getContentType(resourcePath);
        String filename = resourcePath.substring(resourcePath.lastIndexOf('/') + 1);

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + filename + "\"")
                .body(resource);
    }

    /**
     * Delete a file.
     */
    @DeleteMapping("/delete")
    public ResponseEntity<String> deleteFile(@RequestParam("path") String filePath) {
        boolean deleted = fileStorageService.deleteFile(filePath);
        if (deleted) {
            return ResponseEntity.ok("File deleted successfully");
        } else {
            return ResponseEntity.status(404).body("File not found");
        }
    }

    /**
     * Check if a file exists.
     */
    @GetMapping("/exists")
    public ResponseEntity<Boolean> fileExists(@RequestParam("path") String filePath) {
        return ResponseEntity.ok(fileStorageService.fileExists(filePath));
    }
}
