import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiResponse } from '../models/api-response.model';
import { Poll, CreatePollRequest, VotePollRequest } from '../models/poll.model';
import { ApiService } from './api.service';

@Injectable({ providedIn: 'root' })
export class PollService {
  constructor(private api: ApiService) {}

  createPoll(request: CreatePollRequest): Observable<ApiResponse<Poll>> {
    return this.api.post('/poll/create', request);
  }

  getPoll(pollId: string): Observable<ApiResponse<Poll>> {
    return this.api.get(`/poll/get/${pollId}`);
  }

  getAll(page = 0, pageSize = 20): Observable<ApiResponse<Poll[]>> {
    return this.api.get(`/poll/get/all?page=${page}&pageSize=${pageSize}`);
  }

  getActive(): Observable<ApiResponse<Poll[]>> {
    return this.api.get('/poll/get/active');
  }

  search(keyword: string): Observable<ApiResponse<Poll[]>> {
    return this.api.get(`/poll/search?keyword=${encodeURIComponent(keyword)}`);
  }

  vote(request: VotePollRequest): Observable<ApiResponse<Poll>> {
    return this.api.post('/poll/vote', request);
  }
}
