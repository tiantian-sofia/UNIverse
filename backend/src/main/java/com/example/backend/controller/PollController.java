package com.example.backend.controller;

import com.example.backend.dto.DoctorDTO;
import com.example.backend.dto.PollAuthor;
import com.example.backend.dto.PollDTO;
import com.example.backend.dto.SupervisorDTO;
import com.example.backend.dto.request.CreatePollRequest;
import com.example.backend.dto.request.VotePollRequest;
import com.example.backend.dto.response.ApiResponse;
import com.example.backend.service.PollService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/poll")
public class PollController {

    private final PollService pollService;

    public PollController(PollService pollService) {
        this.pollService = pollService;
    }

    @PostMapping("/create")
    public ResponseEntity<ApiResponse<PollDTO>> createPoll(
            @AuthenticationPrincipal Object principal,
            @RequestBody CreatePollRequest request) {
        PollAuthor author = resolvePollAuthor(principal);
        if (author == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.unauthorized("Not authorized to create polls"));
        }
        ApiResponse<PollDTO> response = pollService.createPoll(author, request);
        if (response.isSuccess()) {
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        }
        return ResponseEntity.badRequest().body(response);
    }

    @GetMapping("/get/{pollId}")
    public ResponseEntity<ApiResponse<PollDTO>> getPoll(@PathVariable String pollId) {
        ApiResponse<PollDTO> response = pollService.getPoll(pollId);
        if (response.isSuccess()) {
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @GetMapping("/get/all")
    public ResponseEntity<ApiResponse<List<PollDTO>>> getAllPolls(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        ApiResponse<List<PollDTO>> response = pollService.getAllPolls(page, pageSize);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/get/active")
    public ResponseEntity<ApiResponse<List<PollDTO>>> getActivePolls() {
        ApiResponse<List<PollDTO>> response = pollService.getActivePolls();
        return ResponseEntity.ok(response);
    }

    @GetMapping("/search")
    public ResponseEntity<ApiResponse<List<PollDTO>>> searchPolls(
            @RequestParam String keyword) {
        ApiResponse<List<PollDTO>> response = pollService.searchPolls(keyword);
        if (response.isSuccess()) {
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.badRequest().body(response);
    }

    @PostMapping("/vote")
    public ResponseEntity<ApiResponse<PollDTO>> vote(@RequestBody VotePollRequest request) {
        ApiResponse<PollDTO> response = pollService.vote(request);
        if (response.isSuccess()) {
            return ResponseEntity.ok(response);
        }
        return ResponseEntity.badRequest().body(response);
    }

    private PollAuthor resolvePollAuthor(Object principal) {
        if (principal instanceof DoctorDTO) {
            return (PollAuthor) principal;
        }
        if (principal instanceof SupervisorDTO) {
            return (PollAuthor) principal;
        }
        return null;
    }
}
