import { ComponentFixture, TestBed } from '@angular/core/testing';
import { DocumentListComponent } from './document-list.component';
import { VaultDocument } from '../../models/document.model';

describe('DocumentListComponent', () => {
  let fixture: ComponentFixture<DocumentListComponent>;
  let component: DocumentListComponent;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DocumentListComponent]
    }).compileComponents();

    fixture = TestBed.createComponent(DocumentListComponent);
    component = fixture.componentInstance;
  });

  it('renders AI Summary and AI tags for summarized documents', () => {
    const doc: VaultDocument = {
      id: '123',
      filename: 'quarterly-report.pdf',
      contentType: 'application/pdf',
      fileSize: 2048,
      s3Bucket: 'vault-bucket',
      s3Key: 'documents/123/quarterly-report.pdf',
      aiSummary: 'Revenue grew 18% year-over-year. Cloud services drove the majority of expansion.',
      aiTags: ['finance', 'cloud'],
      summaryStatus: 'SUMMARIZED',
      errorMessage: null,
      createdAt: '2026-12-16T18:00:00Z',
      updatedAt: '2026-12-16T18:01:00Z'
    };
    component.documents = [doc];
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('quarterly-report.pdf');
    expect(text).toContain('Revenue grew 18% year-over-year.');
    expect(text).toContain('finance');
    expect(text).toContain('SUMMARIZED');
  });

  it('shows pending placeholder when AI summary has not arrived yet', () => {
    component.documents = [
      {
        id: '456',
        filename: 'draft.txt',
        contentType: 'text/plain',
        fileSize: 512,
        s3Bucket: 'vault-bucket',
        s3Key: 'documents/456/draft.txt',
        aiSummary: null,
        aiTags: [],
        summaryStatus: 'PENDING',
        errorMessage: null,
        createdAt: '2026-12-16T18:00:00Z',
        updatedAt: '2026-12-16T18:00:00Z'
      }
    ];
    fixture.detectChanges();

    const text = fixture.nativeElement.textContent as string;
    expect(text).toContain('Awaiting AWS Bedrock summary via S3 Lambda trigger');
  });
});
