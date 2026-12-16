import { TestBed } from '@angular/core/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideHttpClient } from '@angular/common/http';
import { DocumentService } from './document.service';
import { VaultDocument } from '../models/document.model';

describe('DocumentService', () => {
  let service: DocumentService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    service = TestBed.inject(DocumentService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('requests document list with query and status filters', () => {
    const mockDocs: VaultDocument[] = [
      {
        id: 'doc-1',
        filename: 'brief.pdf',
        contentType: 'application/pdf',
        fileSize: 1024,
        s3Bucket: 'vault-bucket',
        s3Key: 'documents/doc-1/brief.pdf',
        aiSummary: 'Summary sentence one. Summary sentence two.',
        aiTags: ['aws', 'bedrock'],
        summaryStatus: 'SUMMARIZED',
        errorMessage: null,
        createdAt: '2026-12-16T18:00:00Z',
        updatedAt: '2026-12-16T18:00:10Z'
      }
    ];

    service.listDocuments('bedrock', 'SUMMARIZED').subscribe((docs) => {
      expect(docs.length).toBe(1);
      expect(docs[0].aiSummary).toContain('Summary sentence one');
    });

    const req = httpMock.expectOne('/api/v1/documents?q=bedrock&status=SUMMARIZED');
    expect(req.request.method).toBe('GET');
    req.flush(mockDocs);
  });

  it('uploads a file using multipart FormData', () => {
    const file = new File(['hello bedrock'], 'notes.txt', { type: 'text/plain' });

    service.uploadDocument(file).subscribe((doc) => {
      expect(doc.filename).toBe('notes.txt');
      expect(doc.summaryStatus).toBe('PENDING');
    });

    const req = httpMock.expectOne('/api/v1/documents');
    expect(req.request.method).toBe('POST');
    expect(req.request.body instanceof FormData).toBeTrue();
    req.flush({
      id: 'doc-2',
      filename: 'notes.txt',
      contentType: 'text/plain',
      fileSize: 13,
      s3Bucket: 'vault-bucket',
      s3Key: 'documents/doc-2/notes.txt',
      aiSummary: null,
      aiTags: [],
      summaryStatus: 'PENDING',
      errorMessage: null,
      createdAt: '2026-12-16T18:00:00Z',
      updatedAt: '2026-12-16T18:00:00Z'
    });
  });
});
