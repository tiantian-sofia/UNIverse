package com.example.backend.service;

import com.example.backend.dto.DoctorDTO;
import com.example.backend.dto.PollAuthor;
import com.example.backend.dto.PollDTO;
import com.example.backend.dto.SupervisorDTO;
import com.example.backend.dto.request.CreatePollRequest;
import com.example.backend.dto.request.VotePollRequest;
import com.example.backend.dto.response.ApiResponse;
import com.example.backend.entity.Doctor;
import com.example.backend.entity.Poll;
import com.example.backend.entity.PollOption;
import com.example.backend.entity.Supervisor;
import com.example.backend.repository.DoctorRepo;
import com.example.backend.repository.PollOptionRepo;
import com.example.backend.repository.PollRepo;
import com.example.backend.repository.SupervisorRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PollServiceTest {

    @Mock
    private PollRepo pollRepo;

    @Mock
    private PollOptionRepo pollOptionRepo;

    @Mock
    private DoctorRepo doctorRepo;

    @Mock
    private SupervisorRepo supervisorRepo;

    @InjectMocks
    private PollService pollService;

    private Doctor testDoctor;
    private Supervisor testSupervisor;
    private Poll testPoll;
    private DoctorDTO doctorDTO;
    private SupervisorDTO supervisorDTO;
    private CreatePollRequest createPollRequest;

    @BeforeEach
    void setUp() {
        testDoctor = new Doctor();
        testDoctor.setId(1L);
        testDoctor.setName("Dr. Test");

        testSupervisor = new Supervisor();
        testSupervisor.setId(2L);
        testSupervisor.setName("Supervisor Test");

        testPoll = new Poll();
        testPoll.setTitle("Best time for office hours?");
        testPoll.setStartTime(LocalDateTime.now());
        testPoll.setEndTime(LocalDateTime.now().plusDays(7));
        testPoll.setDoctorCreator(testDoctor);

        PollOption opt1 = new PollOption();
        opt1.setText("Morning");
        opt1.setVoteCount(5);
        testPoll.addOption(opt1);

        PollOption opt2 = new PollOption();
        opt2.setText("Afternoon");
        opt2.setVoteCount(3);
        testPoll.addOption(opt2);

        PollOption opt3 = new PollOption();
        opt3.setText("Evening");
        opt3.setVoteCount(2);
        testPoll.addOption(opt3);

        doctorDTO = new DoctorDTO();
        doctorDTO.setDoctorId("1");

        supervisorDTO = new SupervisorDTO();
        supervisorDTO.setEmployeeId("2");

        createPollRequest = new CreatePollRequest();
        createPollRequest.setPollQuestion("Preferred study format?");
        createPollRequest.setOptions(new String[]{"Online", "In-person", "Hybrid"});
        createPollRequest.setEndDate(LocalDateTime.now().plusDays(5));
    }

    // ==================== CREATE POLL TESTS ====================

    @Test
    void createPoll_WithDoctor_Success() {
        when(doctorRepo.findById(1L)).thenReturn(Optional.of(testDoctor));
        when(pollRepo.save(any(Poll.class))).thenReturn(testPoll);

        ApiResponse<PollDTO> response = pollService.createPoll(doctorDTO, createPollRequest);

        assertTrue(response.isSuccess());
        assertEquals("Created poll successfully", response.getMessage());
        assertNotNull(response.getData());
        verify(doctorRepo).findById(1L);
        verify(pollRepo).save(any(Poll.class));
    }

    @Test
    void createPoll_WithSupervisor_Success() {
        when(supervisorRepo.findById(2L)).thenReturn(Optional.of(testSupervisor));
        when(pollRepo.save(any(Poll.class))).thenReturn(testPoll);

        ApiResponse<PollDTO> response = pollService.createPoll(supervisorDTO, createPollRequest);

        assertTrue(response.isSuccess());
        assertEquals("Created poll successfully", response.getMessage());
        verify(supervisorRepo).findById(2L);
        verify(pollRepo).save(any(Poll.class));
    }

    @Test
    void createPoll_DoctorNotFound_ReturnsBadRequest() {
        when(doctorRepo.findById(1L)).thenReturn(Optional.empty());

        ApiResponse<PollDTO> response = pollService.createPoll(doctorDTO, createPollRequest);

        assertFalse(response.isSuccess());
        assertEquals("Doctor not found", response.getMessage());
        verify(pollRepo, never()).save(any(Poll.class));
    }

    @Test
    void createPoll_InvalidDoctorId_ReturnsBadRequest() {
        doctorDTO.setDoctorId("invalid");

        ApiResponse<PollDTO> response = pollService.createPoll(doctorDTO, createPollRequest);

        assertFalse(response.isSuccess());
        assertEquals("Invalid doctor ID format", response.getMessage());
    }

    @Test
    void createPoll_UnauthorizedUser_ReturnsUnauthorized() {
        class InvalidAuthor implements PollAuthor {}

        ApiResponse<PollDTO> response = pollService.createPoll(new InvalidAuthor(), createPollRequest);

        assertFalse(response.isSuccess());
        assertEquals("This user is not authorized", response.getMessage());
    }

    // ==================== RETRIEVAL TESTS ====================

    @Test
    void getPoll_Success() {
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        ApiResponse<PollDTO> response = pollService.getPoll("1");

        assertTrue(response.isSuccess());
        assertNotNull(response.getData());
        assertEquals("Best time for office hours?", response.getData().getPollQuestion());
    }

    @Test
    void getPoll_NotFound_ReturnsBadRequest() {
        when(pollRepo.findById(999L)).thenReturn(Optional.empty());

        ApiResponse<PollDTO> response = pollService.getPoll("999");

        assertFalse(response.isSuccess());
        assertEquals("Poll not found", response.getMessage());
    }

    @Test
    void getPoll_InvalidId_ReturnsBadRequest() {
        ApiResponse<PollDTO> response = pollService.getPoll("abc");

        assertFalse(response.isSuccess());
        assertEquals("Invalid poll ID format", response.getMessage());
    }

    @Test
    void getAllPolls_Success() {
        List<Poll> polls = Arrays.asList(testPoll);
        Page<Poll> pollPage = new PageImpl<>(polls);
        when(pollRepo.findAll(any(Pageable.class))).thenReturn(pollPage);

        ApiResponse<List<PollDTO>> response = pollService.getAllPolls(0, 10);

        assertTrue(response.isSuccess());
        assertNotNull(response.getData());
        assertEquals(1, response.getData().size());
    }

    @Test
    void getActivePolls_Success() {
        when(pollRepo.findByEndTimeAfter(any(LocalDateTime.class)))
                .thenReturn(Arrays.asList(testPoll));

        ApiResponse<List<PollDTO>> response = pollService.getActivePolls();

        assertTrue(response.isSuccess());
        assertEquals(1, response.getData().size());
    }

    @Test
    void searchPolls_Success() {
        when(pollRepo.findByTitleContainingIgnoreCase("office"))
                .thenReturn(Arrays.asList(testPoll));

        ApiResponse<List<PollDTO>> response = pollService.searchPolls("office");

        assertTrue(response.isSuccess());
        assertEquals(1, response.getData().size());
    }

    @Test
    void searchPolls_EmptyKeyword_ReturnsBadRequest() {
        ApiResponse<List<PollDTO>> response = pollService.searchPolls("");

        assertFalse(response.isSuccess());
        assertEquals("Search keyword cannot be empty", response.getMessage());
    }

    @Test
    void searchPolls_NullKeyword_ReturnsBadRequest() {
        ApiResponse<List<PollDTO>> response = pollService.searchPolls(null);

        assertFalse(response.isSuccess());
        assertEquals("Search keyword cannot be empty", response.getMessage());
    }

    // ==================== VOTE TESTS ====================

    @Test
    void vote_Success() {
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));
        when(pollOptionRepo.incrementVoteCount(any())).thenReturn(1);
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        VotePollRequest request = new VotePollRequest("1", "student1", 0);

        ApiResponse<PollDTO> response = pollService.vote(request);

        assertTrue(response.isSuccess());
        assertEquals("Vote recorded successfully", response.getMessage());
        verify(pollOptionRepo).incrementVoteCount(any());
    }

    @Test
    void vote_PollNotFound_ReturnsBadRequest() {
        when(pollRepo.findById(999L)).thenReturn(Optional.empty());

        VotePollRequest request = new VotePollRequest("999", "student1", 0);

        ApiResponse<PollDTO> response = pollService.vote(request);

        assertFalse(response.isSuccess());
        assertEquals("Poll not found", response.getMessage());
    }

    @Test
    void vote_PollEnded_ReturnsBadRequest() {
        testPoll.setEndTime(LocalDateTime.now().minusDays(1));
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        VotePollRequest request = new VotePollRequest("1", "student1", 0);

        ApiResponse<PollDTO> response = pollService.vote(request);

        assertFalse(response.isSuccess());
        assertEquals("Poll has ended", response.getMessage());
    }

    @Test
    void vote_LastOptionIndex_Success() {
        // This tests the off-by-one fix: voting for the last option (index 2 of 3)
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));
        when(pollOptionRepo.incrementVoteCount(any())).thenReturn(1);

        VotePollRequest request = new VotePollRequest("1", "student1", 2);

        ApiResponse<PollDTO> response = pollService.vote(request);

        assertTrue(response.isSuccess());
        assertEquals("Vote recorded successfully", response.getMessage());
        verify(pollOptionRepo).incrementVoteCount(any());
    }

    @Test
    void vote_IndexEqualsSize_ReturnsBadRequest() {
        // Index == options.size() should be rejected (the original off-by-one bug)
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        VotePollRequest request = new VotePollRequest("1", "student1", 3);

        ApiResponse<PollDTO> response = pollService.vote(request);

        assertFalse(response.isSuccess());
        assertEquals("Invalid poll options", response.getMessage());
        verify(pollOptionRepo, never()).incrementVoteCount(any());
    }

    @Test
    void vote_NegativeIndex_ReturnsBadRequest() {
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        VotePollRequest request = new VotePollRequest("1", "student1", -1);

        ApiResponse<PollDTO> response = pollService.vote(request);

        assertFalse(response.isSuccess());
        assertEquals("Invalid poll options", response.getMessage());
        verify(pollOptionRepo, never()).incrementVoteCount(any());
    }

    @Test
    void vote_IndexFarOutOfBounds_ReturnsBadRequest() {
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        VotePollRequest request = new VotePollRequest("1", "student1", 100);

        ApiResponse<PollDTO> response = pollService.vote(request);

        assertFalse(response.isSuccess());
        assertEquals("Invalid poll options", response.getMessage());
    }

    @Test
    void vote_UsesAtomicIncrement() {
        // Verifies that vote uses atomic incrementVoteCount instead of read-modify-write
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));
        when(pollOptionRepo.incrementVoteCount(any())).thenReturn(1);

        VotePollRequest request = new VotePollRequest("1", "student1", 0);
        pollService.vote(request);

        verify(pollOptionRepo).incrementVoteCount(any());
        verify(pollOptionRepo, never()).save(any(PollOption.class));
    }

    // ==================== DTO CONVERSION TESTS ====================

    @Test
    void convertToDTO_CalculatesPercentagesCorrectly() {
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        ApiResponse<PollDTO> response = pollService.getPoll("1");

        assertTrue(response.isSuccess());
        PollDTO dto = response.getData();
        assertEquals(10, dto.getTotalVotes());
        assertEquals(3, dto.getOptions().length);
        assertEquals(50.0, dto.getOptions()[0].getVotePercentage(), 0.1);
        assertEquals(30.0, dto.getOptions()[1].getVotePercentage(), 0.1);
        assertEquals(20.0, dto.getOptions()[2].getVotePercentage(), 0.1);
    }

    @Test
    void convertToDTO_ActivePollStatus() {
        testPoll.setEndTime(LocalDateTime.now().plusDays(1));
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        ApiResponse<PollDTO> response = pollService.getPoll("1");

        assertEquals("ACTIVE", response.getData().getStatus());
    }

    @Test
    void convertToDTO_ClosedPollStatus() {
        testPoll.setEndTime(LocalDateTime.now().minusDays(1));
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        ApiResponse<PollDTO> response = pollService.getPoll("1");

        assertEquals("CLOSED", response.getData().getStatus());
    }
}
