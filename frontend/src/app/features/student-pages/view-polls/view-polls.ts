import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, RouterLinkActive, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../../core/services/auth.service';
import { PollService } from '../../../core/services/poll.service';
import { PollDTO, VotePollRequest } from '../../../core/models/poll.model';

@Component({
  selector: 'app-view-polls',
  standalone: true,
  imports: [CommonModule, RouterLink, RouterLinkActive, FormsModule],
  templateUrl: './view-polls.html',
  styleUrl: './view-polls.css',
})
export class ViewPolls implements OnInit {
  private router = inject(Router);
  private authService = inject(AuthService);
  private pollService = inject(PollService);

  currentUser: any;
  polls: PollDTO[] = [];
  filteredPolls: PollDTO[] = [];

  // Track which polls the user has voted on (by pollId)
  votedPollIds: Set<string> = new Set();

  searchTerm = '';
  isLoading = true;
  votingInProgress = false;
  successMessage = '';
  errorMessage = '';

  ngOnInit() {
    this.currentUser = this.authService.getCurrentUser();
    if (!this.currentUser) {
      this.router.navigate(['/']);
      return;
    }
    this.loadPolls();
  }

  loadPolls() {
    this.isLoading = true;
    this.errorMessage = '';
    this.pollService.getAllPolls(0, 50).subscribe({
      next: (response) => {
        if (response.success && response.data) {
          this.polls = Array.isArray(response.data) ? response.data : [];
          this.filteredPolls = [...this.polls];
        }
        this.isLoading = false;
      },
      error: () => {
        this.errorMessage = 'Failed to load polls';
        this.isLoading = false;
      },
    });
  }

  vote(poll: PollDTO, optionIndex: number) {
    if (this.votingInProgress || this.votedPollIds.has(poll.pollId)) return;

    this.votingInProgress = true;
    this.successMessage = '';
    this.errorMessage = '';

    const request: VotePollRequest = {
      pollId: poll.pollId,
      voterId: this.currentUser?.studentId || this.currentUser?.id || '0',
      selectedOptionIndex: optionIndex,
    };

    this.pollService.vote(request).subscribe({
      next: (response) => {
        if (response.success && response.data) {
          this.votedPollIds.add(poll.pollId);
          this.successMessage = 'Vote recorded successfully!';

          // Update the poll data with new vote counts
          const updatedPoll = response.data;
          const idx = this.polls.findIndex((p) => p.pollId === poll.pollId);
          if (idx !== -1) {
            this.polls[idx] = updatedPoll;
          }
          const fidx = this.filteredPolls.findIndex((p) => p.pollId === poll.pollId);
          if (fidx !== -1) {
            this.filteredPolls[fidx] = updatedPoll;
          }
        } else {
          this.errorMessage = response.message || 'Failed to vote';
        }
        this.votingInProgress = false;
      },
      error: () => {
        this.errorMessage = 'Failed to submit vote';
        this.votingInProgress = false;
      },
    });
  }

  onSearchChange() {
    if (this.searchTerm.trim().length >= 2) {
      this.pollService.searchPolls(this.searchTerm.trim()).subscribe({
        next: (response) => {
          if (response.success && response.data) {
            this.filteredPolls = Array.isArray(response.data) ? response.data : [];
          }
        },
        error: () => {
          this.filteredPolls = [];
        },
      });
    } else {
      this.filteredPolls = [...this.polls];
    }
  }

  hasVoted(pollId: string): boolean {
    return this.votedPollIds.has(pollId);
  }

  isActive(poll: PollDTO): boolean {
    return poll.status === 'ACTIVE';
  }

  formatDate(dateStr: string): string {
    if (!dateStr) return '';
    try {
      return new Date(dateStr).toLocaleString();
    } catch {
      return dateStr;
    }
  }

  logout() {
    this.authService.logout();
    this.router.navigate(['/']);
  }
}
