import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, RouterLinkActive, Router } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../../core/services/auth.service';
import { PollService } from '../../../core/services/poll.service';
import { PollDTO, CreatePollRequest } from '../../../core/models/poll.model';

@Component({
  selector: 'app-manage-polls',
  standalone: true,
  imports: [CommonModule, RouterLink, RouterLinkActive, FormsModule],
  templateUrl: './manage-polls.html',
  styleUrl: './manage-polls.css',
})
export class ManagePolls implements OnInit {
  private router = inject(Router);
  private authService = inject(AuthService);
  private pollService = inject(PollService);

  currentDoctor: any;
  polls: PollDTO[] = [];
  filteredPolls: PollDTO[] = [];

  // Create form
  newPollQuestion = '';
  newOptions: string[] = ['', ''];
  newEndDate = '';
  isCreating = false;

  // Search
  searchTerm = '';

  isLoading = true;
  successMessage = '';
  errorMessage = '';

  ngOnInit() {
    this.currentDoctor = this.authService.getCurrentUser();
    if (!this.currentDoctor) {
      this.router.navigate(['/']);
      return;
    }
    this.loadPolls();
  }

  loadPolls() {
    this.isLoading = true;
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

  addOption() {
    this.newOptions.push('');
  }

  removeOption(index: number) {
    if (this.newOptions.length > 2) {
      this.newOptions.splice(index, 1);
    }
  }

  createPoll() {
    this.successMessage = '';
    this.errorMessage = '';

    // Validate
    if (!this.newPollQuestion.trim()) {
      this.errorMessage = 'Poll question is required';
      return;
    }

    const validOptions = this.newOptions.filter((o) => o.trim() !== '');
    if (validOptions.length < 2) {
      this.errorMessage = 'At least 2 options are required';
      return;
    }

    if (!this.newEndDate) {
      this.errorMessage = 'End date is required';
      return;
    }

    this.isCreating = true;

    const request: CreatePollRequest = {
      pollQuestion: this.newPollQuestion.trim(),
      options: validOptions,
      endDate: this.newEndDate,
      visibility: 'public',
    };

    this.pollService.createPoll(request).subscribe({
      next: (response) => {
        if (response.success) {
          this.successMessage = 'Poll created successfully!';
          this.resetForm();
          this.loadPolls();
        } else {
          this.errorMessage = response.message || 'Failed to create poll';
        }
        this.isCreating = false;
      },
      error: () => {
        this.errorMessage = 'Failed to create poll';
        this.isCreating = false;
      },
    });
  }

  resetForm() {
    this.newPollQuestion = '';
    this.newOptions = ['', ''];
    this.newEndDate = '';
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
