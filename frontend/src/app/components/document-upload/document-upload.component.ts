import { Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';

const ALLOWED_EXTENSIONS = ['.txt', '.pdf', '.md', '.csv', '.json'];

/**
 * File dropzone and picker for uploading text/PDF documents into S3.
 */
@Component({
  selector: 'app-document-upload',
  standalone: true,
  imports: [CommonModule],
  template: `
    <section
      class="upload-card"
      [class.dragging]="isDragging"
      (dragover)="onDragOver($event)"
      (dragleave)="onDragLeave($event)"
      (drop)="onDrop($event)"
    >
      <div class="upload-content">
        <h2>Upload Document to S3</h2>
        <p class="subtitle">
          Drop a <code>.txt</code>, <code>.pdf</code>, <code>.md</code>, <code>.csv</code>, or <code>.json</code> file
          to trigger asynchronous AWS Bedrock summarization.
        </p>

        <label class="file-btn">
          <input
            type="file"
            accept=".txt,.pdf,.md,.csv,.json"
            [disabled]="uploading"
            (change)="onFileSelected($event)"
          />
          <span>{{ uploading ? 'Uploading to S3...' : 'Choose Document' }}</span>
        </label>

        @if (validationError) {
          <p class="error-msg" role="alert">{{ validationError }}</p>
        }
      </div>
    </section>
  `,
  styles: [`
    .upload-card {
      background: var(--surface);
      border: 2px dashed var(--border);
      border-radius: 12px;
      padding: 1.5rem;
      text-align: center;
      transition: border-color 0.2s ease, background-color 0.2s ease;
    }
    .upload-card.dragging {
      border-color: var(--accent);
      background: var(--surface-elevated);
    }
    h2 {
      margin: 0 0 0.4rem;
      font-size: 1.15rem;
    }
    .subtitle {
      margin: 0 0 1rem;
      color: var(--text-muted);
      font-size: 0.92rem;
    }
    .file-btn {
      display: inline-block;
      background: var(--accent-strong);
      color: #fff;
      padding: 0.6rem 1.25rem;
      border-radius: 8px;
      font-weight: 600;
      font-size: 0.9rem;
      cursor: pointer;
    }
    .file-btn:hover {
      background: var(--accent);
      color: #0f172a;
    }
    .file-btn input[type="file"] {
      display: none;
    }
    .error-msg {
      margin: 0.75rem 0 0;
      color: var(--danger);
      font-size: 0.88rem;
    }
  `]
})
export class DocumentUploadComponent {
  @Input() uploading = false;
  @Output() fileSelected = new EventEmitter<File>();

  isDragging = false;
  validationError: string | null = null;

  onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.isDragging = true;
  }

  onDragLeave(event: DragEvent): void {
    event.preventDefault();
    this.isDragging = false;
  }

  onDrop(event: DragEvent): void {
    event.preventDefault();
    this.isDragging = false;
    const file = event.dataTransfer?.files.item(0);
    if (file) {
      this.validateAndEmit(file);
    }
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.item(0);
    if (file) {
      this.validateAndEmit(file);
      input.value = '';
    }
  }

  private validateAndEmit(file: File): void {
    const lower = file.name.toLowerCase();
    const validExt = ALLOWED_EXTENSIONS.some((ext) => lower.endsWith(ext));
    if (!validExt) {
      this.validationError = `Unsupported file "${file.name}". Allowed: ${ALLOWED_EXTENSIONS.join(', ')}`;
      return;
    }
    if (file.size === 0) {
      this.validationError = 'Selected file is empty.';
      return;
    }
    this.validationError = null;
    this.fileSelected.emit(file);
  }
}
