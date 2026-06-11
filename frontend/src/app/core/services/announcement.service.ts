import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiService } from './api.service';
import { ApiResponse } from '../models/api-response.model';
import { Announcement } from '../models/announcement.model';
import { Course } from '../models/course.model';
import { createAnnouncementRequest } from '../models/createAnnouncementRequest';
@Injectable({
  providedIn: 'root',
})
export class AnnouncementService {
  constructor(private api: ApiService) {}

  getAnnouncementsByCourse(course: any): Observable<ApiResponse<Announcement[]>> {
    // Handle both course object and string
    const courseCode = typeof course === 'string' ? course : course?.courseCode || course?.code;

    if (!courseCode) {
      throw new Error('Course code is required');
    }

    return this.api.get<ApiResponse<Announcement[]>>(
      `/api/announcement/get/course?courseCode=${courseCode}`
    );
  }

  getAllAnnouncements(): Observable<ApiResponse<Announcement[]>> {
    return this.api.get<ApiResponse<Announcement[]>>('/api/announcement/get/all?page=0&pageSize=100');
  }

  getAnnouncementById(announcementId: string): Observable<ApiResponse<Announcement>> {
    return this.api.get<ApiResponse<Announcement>>(`/api/announcement/get/${announcementId}`);
  }

  getAnnouncementsByStatus(status: string): Observable<ApiResponse<Announcement[]>> {
    return this.api.get<ApiResponse<Announcement[]>>(`/api/announcement/get/status?status=${status}`);
  }

  searchAnnouncements(keyword: string): Observable<ApiResponse<Announcement[]>> {
    return this.api.get<ApiResponse<Announcement[]>>(`/api/announcement/search?keyword=${keyword}`);
  }

  deleteAnnouncement(id: number): Observable<ApiResponse<void>> {
    return this.api.delete<ApiResponse<void>>(`/api/announcement/${id}`);
  }

  createAnnouncement(
    announcement: createAnnouncementRequest
  ): Observable<ApiResponse<Announcement>> {
    return this.api.post<ApiResponse<Announcement>>('/api/announcement/create', announcement);
  }

  updateAnnouncement(
    id: number,
    announcement: Announcement
  ): Observable<ApiResponse<Announcement>> {
    return this.api.post<ApiResponse<Announcement>>(`/api/announcement/update/${id}`, announcement);
  }
}
