import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Subscription, interval } from 'rxjs';
import { DocumentService } from './services/document.service';
import { HealthInfo, SummaryStatus, VaultDocument } from './models/document.model';
import { DocumentUploadComponent } from './components/document-upload/document-upload.component';
import { DocumentListComponent } from './components/document-list/document-list.component';

/**
 * Root shell coordinating document uploads, RDS list queries, and live polling for Bedrock summaries.
 */
@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, DocumentUploadComponent, DocumentListComponent],
  template: `
    <main class="container">
      <header class="page-header">
        <div>
          <h1>Bedrock Document Vault</h1>
          <p class="tagline">
            S3 Event-Driven Document Storage &amp; Asynchronous AWS Bedrock AI Summarization
          </p>
        </div>

        @if (health) {
          <div class="health-pill">
            <span class="dot"></span>
            <span>{{ health.bedrockModelId }}</span>
          </div>
        }
      </header>

      @if (bannerError) {
        <div class="banner-error" role="alert">
          <span>{{ bannerError }}</span>
          <button type="button" (click)="bannerError = null">Dismiss</button>
        </div>
      }

      <app-document-upload
        [uploading]="uploading"
        (fileSelected)="onUpload($event)"
      />

      <app-document-list
        [documents]="documents"
        [loading]="loading"
        [summarizingId]="summarizingId"
        (filterChanged)="onFilterChanged($event)"
        (refreshRequested)="loadDocuments()"
        (summarizeRequested)="onSummarizeNow($event)"
        (deleteRequested)="onDelete($event)"
      />
    </main>
  `,
  styles: [`
    .container {
      max-width: 1120px;
      margin: 0 auto;
      padding: 2rem 1.25rem 3rem;
      display: flex;
      flex-direction: column;
      gap: 1.5rem;
    }
    .page-header {
      display: flex;
      flex-wrap: wrap;
      justify-content: space-between;
      align-items: center;
      gap: 1rem;
    }
    h1 {
      margin: 0;
      font-size: 1.75rem;
    }
    .tagline {
      margin: 0.25rem 0 0;
      color: var(--text-muted);
      font-size: 0.95rem;
    }
    .health-pill {
      display: inline-flex;
      align-items: center;
      gap: 0.5rem;
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 999px;
      padding: 0.4rem 0.85rem;
      font-size: 0.8rem;
      color: var(--accent);
    }
    .dot {
      width: 8px;
      height: 8px;
      border-radius: 50%;
      background: var(--success);
    }
    .banner-error {
      display: flex;
      justify-content: space-between;
      align-items: center;
      background: rgba(239, 68, 68, 0.16);
      border: 1px solid var(--danger);
      border-radius: 8px;
      padding: 0.75rem 1rem;
      color: #fecaca;
    }
    .banner-error button {
      background: transparent;
      border: 1px solid #fecaca;
      color: #fecaca;
      border-radius: 6px;
      padding: 0.25rem 0.6rem;
    }
  `]
})
export class AppComponent implements OnInit, OnDestroy {
  documents: VaultDocument[] = [];
  health: HealthInfo | null = null;
  loading = false;
  uploading = false;
  summarizingId: string | null = null;
  bannerError: string | null = null;

  private activeQuery = '';
  private activeStatus: SummaryStatus | '' = '';
  private pollSub?: Subscription;

  constructor(private readonly documentService: DocumentService) {}

  ngOnInit(): void {
    this.loadHealth();
    this.loadDocuments();
    this.pollSub = interval(5000).subscribe(() => {
      if (this.hasInFlightSummaries()) {
        this.loadDocuments(false);
      }
    });
  }

  ngOnDestroy(): void {
    this.pollSub?.unsubscribe();
  }

  loadHealth(): void {
    this.documentService.getHealth().subscribe({
      next: (info) => (this.health = info),
      error: () => {
        this.health = null;
      }
    });
  }

  loadDocuments(showSpinner = true): void {
    if (showSpinner) {
      this.loading = true;
    }
    this.documentService.listDocuments(this.activeQuery, this.activeStatus).subscribe({
      next: (docs) => {
        this.documents = docs;
        this.loading = false;
      },
      error: (err) => {
        this.loading = false;
        this.bannerError = err?.error?.message || 'Failed to load documents from API.';
      }
    });
  }

  onFilterChanged(filter: { query: string; status: SummaryStatus | '' }): void {
    this.activeQuery = filter.query;
    this.activeStatus = filter.status;
    this.loadDocuments();
  }

  onUpload(file: File): void {
    this.uploading = true;
    this.bannerError = null;
    this.documentService.uploadDocument(file).subscribe({
      next: (created) => {
        this.uploading = false;
        this.documents = [created, ...this.documents];
      },
      error: (err) => {
        this.uploading = false;
        this.bannerError = err?.error?.message || 'Document upload failed.';
      }
    });
  }

  onSummarizeNow(id: string): void {
    this.summarizingId = id;
    this.bannerError = null;
    this.documentService.summarizeNow(id).subscribe({
      next: (updated) => {
        this.summarizingId = null;
        this.documents = this.documents.map((d) => (d.id === updated.id ? updated : d));
      },
      error: (err) => {
        this.summarizingId = null;
        this.bannerError = err?.error?.message || 'Failed to summarize document.';
        this.loadDocuments(false);
      }
    });
  }

  onDelete(id: string): void {
    this.documentService.deleteDocument(id).subscribe({
      next: () => {
        this.documents = this.documents.filter((d) => d.id !== id);
      },
      error: (err) => {
        this.bannerError = err?.error?.message || 'Failed to delete document.';
      }
    });
  }

  private hasInFlightSummaries(): boolean {
    return this.documents.some(
      (doc) => doc.summaryStatus === 'PENDING' || doc.summaryStatus === 'PROCESSING'
    );
  }
}
