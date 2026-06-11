package com.example.backend.service;

import com.example.backend.dto.DoctorDTO;
import com.example.backend.dto.PollDTO;
import com.example.backend.dto.PostAuthor;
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
import java.util.*;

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

    @BeforeEach
    void setUp() {
        // Setup test doctor
        testDoctor = new Doctor();
        testDoctor.setId(1L);
        testDoctor.setName("Dr. Smith");

        // Setup test supervisor
        testSupervisor = new Supervisor();
        testSupervisor.setId(2L);
        testSupervisor.setName("Supervisor Jones");

        // Setup test poll with 3 options
        testPoll = new Poll();
        testPoll.setId(1L);
        testPoll.setTitle("Best programming language?");
        testPoll.setStartTime(LocalDateTime.now().minusDays(1));
        testPoll.setEndTime(LocalDateTime.now().plusDays(7));
        testPoll.setDoctorCreator(testDoctor);

        PollOption option1 = new PollOption();
        option1.setId(1L);
        option1.setText("Java");
        option1.setVoteCount(5);
        option1.setPoll(testPoll);

        PollOption option2 = new PollOption();
        option2.setId(2L);
        option2.setText("Python");
        option2.setVoteCount(10);
        option2.setPoll(testPoll);

        PollOption option3 = new PollOption();
        option3.setId(3L);
        option3.setText("JavaScript");
        option3.setVoteCount(3);
        option3.setPoll(testPoll);

        testPoll.setOptions(new ArrayList<>(List.of(option1, option2, option3)));

        // Setup DTOs
        doctorDTO = new DoctorDTO();
        doctorDTO.setDoctorId("1");
        doctorDTO.setFullName("Dr. Smith");

        supervisorDTO = new SupervisorDTO();
        supervisorDTO.setEmployeeId("2");
        supervisorDTO.setFullName("Supervisor Jones");
    }

    // ==================== Create Poll Tests ====================

    @Test
    void createPoll_WithDoctor_Success() {
        // Arrange
        CreatePollRequest request = new CreatePollRequest(
                "Favorite framework?",
                new String[]{"React", "Angular", "Vue"},
                LocalDateTime.now().plusDays(3),
                "public"
        );

        when(doctorRepo.findById(1L)).thenReturn(Optional.of(testDoctor));
        when(pollRepo.save(any(Poll.class))).thenAnswer(invocation -> {
            Poll saved = invocation.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        // Act
        ApiResponse<PollDTO> response = pollService.createPoll(doctorDTO, request);

        // Assert
        assertTrue(response.isSuccess());
        assertNotNull(response.getData());
        assertEquals("Favorite framework?", response.getData().getPollQuestion());
        assertEquals(3, response.getData().getOptions().length);
        assertEquals("ACTIVE", response.getData().getStatus());
        verify(pollRepo).save(any(Poll.class));
    }

    @Test
    void createPoll_WithSupervisor_Success() {
        // Arrange
        CreatePollRequest request = new CreatePollRequest(
                "Meeting time?",
                new String[]{"9 AM", "2 PM"},
                LocalDateTime.now().plusDays(1),
                "public"
        );

        when(supervisorRepo.findById(2L)).thenReturn(Optional.of(testSupervisor));
        when(pollRepo.save(any(Poll.class))).thenAnswer(invocation -> {
            Poll saved = invocation.getArgument(0);
            saved.setId(11L);
            return saved;
        });

        // Act
        ApiResponse<PollDTO> response = pollService.createPoll(supervisorDTO, request);

        // Assert
        assertTrue(response.isSuccess());
        assertNotNull(response.getData());
        assertEquals("Meeting time?", response.getData().getPollQuestion());
        verify(pollRepo).save(any(Poll.class));
    }

    @Test
    void createPoll_DoctorNotFound_ReturnsBadRequest() {
        // Arrange
        CreatePollRequest request = new CreatePollRequest(
                "Test?",
                new String[]{"A", "B"},
                LocalDateTime.now().plusDays(1),
                "public"
        );

        when(doctorRepo.findById(1L)).thenReturn(Optional.empty());

        // Act
        ApiResponse<PollDTO> response = pollService.createPoll(doctorDTO, request);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("Doctor not found", response.getMessage());
        verify(pollRepo, never()).save(any());
    }

    // ==================== Get Poll Tests ====================

    @Test
    void getPoll_ExistingPoll_Success() {
        // Arrange
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        // Act
        ApiResponse<PollDTO> response = pollService.getPoll("1");

        // Assert
        assertTrue(response.isSuccess());
        assertNotNull(response.getData());
        assertEquals("1", response.getData().getPollId());
        assertEquals("Best programming language?", response.getData().getPollQuestion());
        assertEquals(3, response.getData().getOptions().length);
        assertEquals(18, response.getData().getTotalVotes());
    }

    @Test
    void getPoll_NotFound_ReturnsBadRequest() {
        // Arrange
        when(pollRepo.findById(999L)).thenReturn(Optional.empty());

        // Act
        ApiResponse<PollDTO> response = pollService.getPoll("999");

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("Poll not found", response.getMessage());
    }

    @Test
    void getPoll_InvalidId_ReturnsBadRequest() {
        // Act
        ApiResponse<PollDTO> response = pollService.getPoll("abc");

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("Invalid poll ID format", response.getMessage());
    }

    // ==================== Get All Polls Tests ====================

    @Test
    void getAllPolls_ReturnsPolls() {
        // Arrange
        List<Poll> polls = List.of(testPoll);
        Page<Poll> page = new PageImpl<>(polls);
        when(pollRepo.findAll(any(Pageable.class))).thenReturn(page);

        // Act
        ApiResponse<List<PollDTO>> response = pollService.getAllPolls(0, 10);

        // Assert
        assertTrue(response.isSuccess());
        assertNotNull(response.getData());
        assertEquals(1, response.getData().size());
    }

    // ==================== Search Polls Tests ====================

    @Test
    void searchPolls_WithKeyword_ReturnsResults() {
        // Arrange
        when(pollRepo.findByTitleContainingIgnoreCase("programming"))
                .thenReturn(List.of(testPoll));

        // Act
        ApiResponse<List<PollDTO>> response = pollService.searchPolls("programming");

        // Assert
        assertTrue(response.isSuccess());
        assertNotNull(response.getData());
        assertEquals(1, response.getData().size());
        assertEquals("Best programming language?", response.getData().get(0).getPollQuestion());
    }

    @Test
    void searchPolls_EmptyKeyword_ReturnsBadRequest() {
        // Act
        ApiResponse<List<PollDTO>> response = pollService.searchPolls("");

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("Search keyword cannot be empty", response.getMessage());
    }

    @Test
    void searchPolls_NullKeyword_ReturnsBadRequest() {
        // Act
        ApiResponse<List<PollDTO>> response = pollService.searchPolls(null);

        // Assert
        assertFalse(response.isSuccess());
    }

    // ==================== Vote Tests ====================

    @Test
    void vote_ValidIndex_Success() {
        // Arrange
        VotePollRequest request = new VotePollRequest("1", "100", 1);
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));
        when(pollOptionRepo.incrementVoteCount(2L)).thenReturn(1);

        // After increment, simulate reload with updated count
        Poll reloadedPoll = new Poll();
        reloadedPoll.setId(1L);
        reloadedPoll.setTitle("Best programming language?");
        reloadedPoll.setStartTime(LocalDateTime.now().minusDays(1));
        reloadedPoll.setEndTime(LocalDateTime.now().plusDays(7));

        PollOption opt1 = new PollOption();
        opt1.setId(1L);
        opt1.setText("Java");
        opt1.setVoteCount(5);
        opt1.setPoll(reloadedPoll);

        PollOption opt2 = new PollOption();
        opt2.setId(2L);
        opt2.setText("Python");
        opt2.setVoteCount(11);  // incremented
        opt2.setPoll(reloadedPoll);

        PollOption opt3 = new PollOption();
        opt3.setId(3L);
        opt3.setText("JavaScript");
        opt3.setVoteCount(3);
        opt3.setPoll(reloadedPoll);

        reloadedPoll.setOptions(new ArrayList<>(List.of(opt1, opt2, opt3)));
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll)).thenReturn(Optional.of(reloadedPoll));

        // Act
        ApiResponse<PollDTO> response = pollService.vote(request);

        // Assert
        assertTrue(response.isSuccess());
        assertEquals("Vote recorded successfully", response.getMessage());
        verify(pollOptionRepo).incrementVoteCount(2L);
    }

    @Test
    void vote_LastOption_Success() {
        // Arrange — vote for the last option (index = size - 1 = 2)
        VotePollRequest request = new VotePollRequest("1", "100", 2);
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));
        when(pollOptionRepo.incrementVoteCount(3L)).thenReturn(1);

        Poll reloadedPoll = new Poll();
        reloadedPoll.setId(1L);
        reloadedPoll.setTitle("Best programming language?");
        reloadedPoll.setStartTime(LocalDateTime.now().minusDays(1));
        reloadedPoll.setEndTime(LocalDateTime.now().plusDays(7));

        PollOption opt1 = new PollOption();
        opt1.setId(1L);
        opt1.setText("Java");
        opt1.setVoteCount(5);
        opt1.setPoll(reloadedPoll);

        PollOption opt2 = new PollOption();
        opt2.setId(2L);
        opt2.setText("Python");
        opt2.setVoteCount(10);
        opt2.setPoll(reloadedPoll);

        PollOption opt3 = new PollOption();
        opt3.setId(3L);
        opt3.setText("JavaScript");
        opt3.setVoteCount(4);  // incremented
        opt3.setPoll(reloadedPoll);

        reloadedPoll.setOptions(new ArrayList<>(List.of(opt1, opt2, opt3)));
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll)).thenReturn(Optional.of(reloadedPoll));

        // Act
        ApiResponse<PollDTO> response = pollService.vote(request);

        // Assert — last option should work without error
        assertTrue(response.isSuccess());
        verify(pollOptionRepo).incrementVoteCount(3L);
    }

    @Test
    void vote_IndexEqualToSize_ReturnsBadRequest() {
        // Arrange — index=3 with 3 options (size=3), should fail (Bug 1 fix)
        VotePollRequest request = new VotePollRequest("1", "100", 3);
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        // Act
        ApiResponse<PollDTO> response = pollService.vote(request);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("Invalid poll options", response.getMessage());
        verify(pollOptionRepo, never()).incrementVoteCount(anyLong());
    }

    @Test
    void vote_NullIndex_ReturnsBadRequest() {
        // Arrange
        VotePollRequest request = new VotePollRequest("1", "100", null);
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        // Act
        ApiResponse<PollDTO> response = pollService.vote(request);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("Invalid poll options", response.getMessage());
    }

    @Test
    void vote_ExpiredPoll_ReturnsBadRequest() {
        // Arrange
        testPoll.setEndTime(LocalDateTime.now().minusDays(1));
        VotePollRequest request = new VotePollRequest("1", "100", 0);
        when(pollRepo.findById(1L)).thenReturn(Optional.of(testPoll));

        // Act
        ApiResponse<PollDTO> response = pollService.vote(request);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("Poll has ended", response.getMessage());
        verify(pollOptionRepo, never()).incrementVoteCount(anyLong());
    }

    @Test
    void vote_PollNotFound_ReturnsBadRequest() {
        // Arrange
        VotePollRequest request = new VotePollRequest("999", "100", 0);
        when(pollRepo.findById(999L)).thenReturn(Optional.empty());

        // Act
        ApiResponse<PollDTO> response = pollService.vote(request);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("Poll not found", response.getMessage());
    }

    @Test
    void vote_InvalidPollId_ReturnsBadRequest() {
        // Arrange
        VotePollRequest request = new VotePollRequest("abc", "100", 0);

        // Act
        ApiResponse<PollDTO> response = pollService.vote(request);

        // Assert
        assertFalse(response.isSuccess());
        assertEquals("Invalid ID format", response.getMessage());
    }

    // ==================== Active Polls Tests ====================

    @Test
    void getActivePolls_ReturnsOnlyFutureEndTimes() {
        // Arrange
        when(pollRepo.findByEndTimeAfter(any(LocalDateTime.class)))
                .thenReturn(List.of(testPoll));

        // Act
        ApiResponse<List<PollDTO>> response = pollService.getActivePolls();

        // Assert
        assertTrue(response.isSuccess());
        assertEquals(1, response.getData().size());
        assertEquals("ACTIVE", response.getData().get(0).getStatus());
        verify(pollRepo).findByEndTimeAfter(any(LocalDateTime.class));
    }
}
