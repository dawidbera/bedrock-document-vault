import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { HealthInfo, SummaryStatus, VaultDocument } from '../models/document.model';

/**
 * HTTP client service communicating with the Spring Boot Document Vault API.
 */
@Injectable({
  providedIn: 'root'
})
export class DocumentService {
  private readonly baseUrl = '/api/v1';

  constructor(private readonly http: HttpClient) {}

  getHealth(): Observable<HealthInfo> {
    return this.http.get<HealthInfo>(`${this.baseUrl}/health`);
  }

  listDocuments(query?: string, status?: SummaryStatus | ''): Observable<VaultDocument[]> {
    let params = new HttpParams();
    if (query && query.trim().length > 0) {
      params = params.set('q', query.trim());
    }
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<VaultDocument[]>(`${this.baseUrl}/documents`, { params });
  }

  uploadDocument(file: File): Observable<VaultDocument> {
    const formData = new FormData();
    formData.append('file', file, file.name);
    return this.http.post<VaultDocument>(`${this.baseUrl}/documents`, formData);
  }

  summarizeNow(id: string): Observable<VaultDocument> {
    return this.http.post<VaultDocument>(`${this.baseUrl}/documents/${id}/summarize`, {});
  }

  deleteDocument(id: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/documents/${id}`);
  }

  getDownloadUrl(id: string): string {
    return `${this.baseUrl}/documents/${id}/download`;
  }
}
