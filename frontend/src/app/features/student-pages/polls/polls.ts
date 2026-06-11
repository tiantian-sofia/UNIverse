import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { PollService } from '../../../core/services/poll.service';
import { Poll, VotePollRequest } from '../../../core/models/poll.model';

@Component({
  selector: 'app-student-polls',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, RouterLinkActive],
  templateUrl: './polls.html',
  styleUrl: './polls.css',
})
export class Polls implements OnInit {
  private router = inject(Router);
  private authService = inject(AuthService);
  pollService = inject(PollService);

  currentUser: any;
  polls: Poll[] = [];
  filterText = '';
  activeTab: 'all' | 'active' = 'all';
  isLoading = true;
  votingPollId: string | null = null;

  statusMessage = '';
  statusType: 'success' | 'error' | '' = '';

  ngOnInit(): void {
    this.currentUser = this.authService.getCurrentUser();
    this.loadPolls();
  }

  loadPolls(): void {
    this.isLoading = true;
    this.pollService.getAll(0, 50).subscribe({
      next: (res) => {
        const data = res.data;
        this.polls = Array.isArray(data) ? data : data ? [data] : [];
        this.isLoading = false;
      },
      error: () => {
        this.isLoading = false;
        this.toast('Failed to load polls.', 'error');
      },
    });
  }

  filteredPolls(): Poll[] {
    let list = this.polls;
    if (this.activeTab === 'active') {
      list = list.filter((p) => p.status === 'ACTIVE');
    }
    const text = this.filterText?.trim().toLowerCase() || '';
    if (!text) return list;
    return list.filter((p) =>
      (p.pollQuestion || '').toLowerCase().includes(text)
    );
  }

  searchPolls(): void {
    const keyword = this.filterText?.trim();
    if (!keyword) {
      this.loadPolls();
      return;
    }
    this.isLoading = true;
    this.pollService.search(keyword).subscribe({
      next: (res) => {
        const data = res.data;
        this.polls = Array.isArray(data) ? data : data ? [data] : [];
        this.isLoading = false;
      },
      error: () => {
        this.isLoading = false;
        this.toast('Search failed.', 'error');
      },
    });
  }

  vote(poll: Poll, optionIndex: number): void {
    if (poll.status !== 'ACTIVE') {
      this.toast('This poll has ended.', 'error');
      return;
    }
    this.votingPollId = poll.pollId;
    const request: VotePollRequest = {
      pollId: poll.pollId,
      voterId: this.currentUser?.studentId || this.currentUser?.id || '',
      selectedOptionIndex: optionIndex,
    };
    this.pollService.vote(request).subscribe({
      next: (res) => {
        if (res.data) {
          const idx = this.polls.findIndex((p) => p.pollId === poll.pollId);
          if (idx !== -1) {
            this.polls[idx] = res.data;
          }
        }
        this.votingPollId = null;
        this.toast('Vote recorded!', 'success');
      },
      error: () => {
        this.votingPollId = null;
        this.toast('Failed to record vote.', 'error');
      },
    });
  }

  toast(msg: string, type: 'success' | 'error') {
    this.statusMessage = msg;
    this.statusType = type;
    setTimeout(() => {
      this.statusMessage = '';
      this.statusType = '';
    }, 4000);
  }

  logout() {
    this.authService.logout();
    this.router.navigate(['/']);
  }
}
