import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { ApiService } from './api.service';
import { Student } from '../models/student.model';
import { Course } from '../models/course.model';
import { Assignment } from '../models/assignment.model';
import { Grade } from '../models/grade.model';
import { ApiResponse, PaginatedResponse } from '../models/api-response.model';

@Injectable({
  providedIn: 'root'
})
export class StudentService {
  constructor(private api: ApiService) {}

  getStudentById(id: number): Observable<ApiResponse<Student>> {
    return this.api.get<ApiResponse<Student>>(`/api/students/${id}`);
  }

  getStudentByEmail(email: string): Observable<ApiResponse<Student>> {
    return this.api.get<ApiResponse<Student>>(`/api/students/email/${email}`);
  }

  getAllStudents(page: number = 0, size: number = 10): Observable<ApiResponse<PaginatedResponse<Student>>> {
    return this.api.get<ApiResponse<PaginatedResponse<Student>>>(`/api/students?page=${page}&size=${size}`);
  }

  updateStudent(id: number, student: Student): Observable<ApiResponse<Student>> {
    return this.api.put<ApiResponse<Student>>(`/api/students/${id}`, student);
  }

  deleteStudent(id: number): Observable<ApiResponse<void>> {
    return this.api.delete<ApiResponse<void>>(`/api/students/${id}`);
  }

  getStudentCourses(studentId: number): Observable<ApiResponse<Course[]>> {
    return this.api.get<ApiResponse<Course[]>>(`/api/students/${studentId}/courses`);
  }

  getStudentAssignments(studentId: number): Observable<ApiResponse<Assignment[]>> {
    return this.api.get<ApiResponse<Assignment[]>>(`/api/students/${studentId}/assignments`);
  }

  getStudentGrades(studentId: number): Observable<ApiResponse<Grade[]>> {
    return this.api.get<ApiResponse<Grade[]>>(`/api/students/${studentId}/grades`);
  }

  enrollInCourse(studentId: number, courseId: number): Observable<ApiResponse<any>> {
    return this.api.post<ApiResponse<any>>(`/api/students/${studentId}/enroll/${courseId}`, {});
  }

  unenrollFromCourse(studentId: number, courseId: number): Observable<ApiResponse<any>> {
    return this.api.post<ApiResponse<any>>(`/api/students/${studentId}/unenroll/${courseId}`, {});
  }
}
