import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiService } from './api.service';
import { ApiResponse } from '../models/api-response.model';
import {
  PollDTO,
  CreatePollRequest,
  VotePollRequest,
} from '../models/poll.model';

@Injectable({
  providedIn: 'root',
})
export class PollService {
  constructor(private api: ApiService) {}

  createPoll(request: CreatePollRequest): Observable<ApiResponse<PollDTO>> {
    return this.api.post<ApiResponse<PollDTO>>('/poll/create', request);
  }

  getPoll(pollId: string): Observable<ApiResponse<PollDTO>> {
    return this.api.get<ApiResponse<PollDTO>>(`/poll/get/${pollId}`);
  }

  getAllPolls(page: number = 0, pageSize: number = 20): Observable<ApiResponse<PollDTO[]>> {
    return this.api.get<ApiResponse<PollDTO[]>>(`/poll/get/all?page=${page}&pageSize=${pageSize}`);
  }

  searchPolls(keyword: string): Observable<ApiResponse<PollDTO[]>> {
    return this.api.get<ApiResponse<PollDTO[]>>(`/poll/search?keyword=${keyword}`);
  }

  vote(request: VotePollRequest): Observable<ApiResponse<PollDTO>> {
    return this.api.post<ApiResponse<PollDTO>>('/poll/vote', request);
  }
}
