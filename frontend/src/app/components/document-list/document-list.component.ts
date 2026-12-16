import { Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { SummaryStatus, VaultDocument } from '../../models/document.model';

/**
 * Displays vault documents along with their Bedrock AI Summary, tags, and status controls.
 */
@Component({
  selector: 'app-document-list',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="list-section">
      <div class="toolbar">
        <input
          type="search"
          class="search-input"
          placeholder="Search filename, AI summary, or tags..."
          [(ngModel)]="searchQuery"
          (ngModelChange)="emitFilterChange()"
          aria-label="Search documents"
        />

        <select
          class="status-select"
          [(ngModel)]="selectedStatus"
          (ngModelChange)="emitFilterChange()"
          aria-label="Filter by status"
        >
          <option value="">All statuses</option>
          <option value="SUMMARIZED">Summarized</option>
          <option value="PENDING">Pending</option>
          <option value="PROCESSING">Processing</option>
          <option value="FAILED">Failed</option>
        </select>

        <button type="button" class="btn-secondary" (click)="refreshRequested.emit()">
          Refresh
        </button>
      </div>

      @if (loading) {
        <p class="empty-state">Loading documents...</p>
      } @else if (documents.length === 0) {
        <p class="empty-state">No documents found. Upload a text or PDF file above to generate an AI summary.</p>
      } @else {
        <div class="table-wrap">
          <table class="doc-table">
            <thead>
              <tr>
                <th>Document</th>
                <th>Status</th>
                <th>AI Summary</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              @for (doc of documents; track doc.id) {
                <tr class="doc-row">
                  <td class="doc-meta">
                    <div class="doc-name">{{ doc.filename }}</div>
                    <div class="doc-sub">
                      {{ formatBytes(doc.fileSize) }} · {{ doc.contentType }}
                    </div>
                    <div class="doc-key" title="{{ doc.s3Key }}">{{ doc.s3Key }}</div>
                  </td>

                  <td>
                    <span class="status-badge" [class]="'status-' + doc.summaryStatus.toLowerCase()">
                      {{ doc.summaryStatus }}
                    </span>
                  </td>

                  <td class="summary-cell">
                    @if (doc.aiSummary) {
                      <p class="ai-summary-text">{{ doc.aiSummary }}</p>
                    } @else if (doc.summaryStatus === 'FAILED') {
                      <p class="summary-error">{{ doc.errorMessage || 'Summarization failed.' }}</p>
                    } @else {
                      <p class="summary-pending">Awaiting AWS Bedrock summary via S3 Lambda trigger...</p>
                    }

                    @if (doc.aiTags.length > 0) {
                      <div class="tag-list">
                        @for (tag of doc.aiTags; track tag) {
                          <span class="tag-pill">{{ tag }}</span>
                        }
                      </div>
                    }
                  </td>

                  <td class="actions-cell">
                    <button
                      type="button"
                      class="btn-action"
                      [disabled]="summarizingId === doc.id"
                      (click)="summarizeRequested.emit(doc.id)"
                    >
                      {{ summarizingId === doc.id ? 'Summarizing...' : 'Summarize Now' }}
                    </button>
                    <a
                      class="btn-link"
                      [href]="'/api/v1/documents/' + doc.id + '/download'"
                      target="_blank"
                      rel="noopener"
                    >
                      Download
                    </a>
                    <button
                      type="button"
                      class="btn-danger"
                      (click)="deleteRequested.emit(doc.id)"
                    >
                      Delete
                    </button>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      }
    </section>
  `,
  styles: [`
    .list-section {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 12px;
      padding: 1.25rem;
    }
    .toolbar {
      display: flex;
      flex-wrap: wrap;
      gap: 0.75rem;
      margin-bottom: 1rem;
    }
    .search-input {
      flex: 1;
      min-width: 220px;
      padding: 0.55rem 0.8rem;
      border-radius: 8px;
      border: 1px solid var(--border);
      background: var(--bg);
      color: var(--text);
    }
    .status-select {
      padding: 0.55rem 0.8rem;
      border-radius: 8px;
      border: 1px solid var(--border);
      background: var(--bg);
      color: var(--text);
    }
    .btn-secondary, .btn-action, .btn-danger, .btn-link {
      padding: 0.45rem 0.8rem;
      border-radius: 6px;
      border: 1px solid var(--border);
      font-size: 0.84rem;
      text-decoration: none;
      display: inline-block;
    }
    .btn-secondary {
      background: var(--surface-elevated);
      color: var(--text);
    }
    .btn-action {
      background: rgba(56, 189, 248, 0.14);
      border-color: var(--accent);
      color: var(--accent);
    }
    .btn-link {
      background: transparent;
      color: var(--text);
    }
    .btn-danger {
      background: rgba(239, 68, 68, 0.15);
      border-color: var(--danger);
      color: #fca5a5;
    }
    .table-wrap {
      overflow-x: auto;
    }
    .doc-table {
      width: 100%;
      border-collapse: collapse;
      text-align: left;
    }
    .doc-table th, .doc-table td {
      padding: 0.9rem 0.75rem;
      border-bottom: 1px solid var(--border);
      vertical-align: top;
    }
    .doc-table th {
      color: var(--text-muted);
      font-size: 0.8rem;
      text-transform: uppercase;
      letter-spacing: 0.04em;
    }
    .doc-name {
      font-weight: 600;
    }
    .doc-sub, .doc-key {
      font-size: 0.78rem;
      color: var(--text-muted);
    }
    .doc-key {
      max-width: 240px;
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .status-badge {
      display: inline-block;
      padding: 0.22rem 0.55rem;
      border-radius: 999px;
      font-size: 0.74rem;
      font-weight: 700;
    }
    .status-summarized {
      background: rgba(34, 197, 94, 0.18);
      color: #86efac;
    }
    .status-pending {
      background: rgba(245, 158, 11, 0.18);
      color: #fcd34d;
    }
    .status-processing {
      background: rgba(129, 140, 248, 0.2);
      color: #c7d2fe;
    }
    .status-failed {
      background: rgba(239, 68, 68, 0.2);
      color: #fca5a5;
    }
    .ai-summary-text {
      margin: 0;
      font-size: 0.92rem;
    }
    .summary-pending {
      margin: 0;
      color: var(--text-muted);
      font-style: italic;
      font-size: 0.88rem;
    }
    .summary-error {
      margin: 0;
      color: #fca5a5;
      font-size: 0.88rem;
    }
    .tag-list {
      display: flex;
      flex-wrap: wrap;
      gap: 0.35rem;
      margin-top: 0.5rem;
    }
    .tag-pill {
      background: var(--bg);
      border: 1px solid var(--border);
      color: var(--accent);
      border-radius: 999px;
      padding: 0.12rem 0.55rem;
      font-size: 0.75rem;
    }
    .actions-cell {
      display: flex;
      flex-wrap: wrap;
      gap: 0.4rem;
      min-width: 190px;
    }
    .empty-state {
      text-align: center;
      color: var(--text-muted);
      padding: 2rem 1rem;
    }
  `]
})
export class DocumentListComponent {
  @Input() documents: VaultDocument[] = [];
  @Input() loading = false;
  @Input() summarizingId: string | null = null;

  @Output() filterChanged = new EventEmitter<{ query: string; status: SummaryStatus | '' }>();
  @Output() refreshRequested = new EventEmitter<void>();
  @Output() summarizeRequested = new EventEmitter<string>();
  @Output() deleteRequested = new EventEmitter<string>();

  searchQuery = '';
  selectedStatus: SummaryStatus | '' = '';

  emitFilterChange(): void {
    this.filterChanged.emit({
      query: this.searchQuery,
      status: this.selectedStatus
    });
  }

  formatBytes(bytes: number): string {
    if (bytes < 1024) {
      return `${bytes} B`;
    }
    if (bytes < 1024 * 1024) {
      return `${(bytes / 1024).toFixed(1)} KB`;
    }
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  }
}
