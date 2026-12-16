import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AppComponent } from './app.component';
import { DocumentService } from './services/document.service';

describe('AppComponent', () => {
  it('loads health metadata and documents on initialization', async () => {
    const spy = jasmine.createSpyObj<DocumentService>('DocumentService', [
      'getHealth',
      'listDocuments',
      'uploadDocument',
      'summarizeNow',
      'deleteDocument',
      'getDownloadUrl'
    ]);
    spy.getHealth.and.returnValue(of({
      status: 'UP',
      service: 'bedrock-document-vault',
      s3Bucket: 'vault-bucket',
      bedrockModelId: 'anthropic.claude-3-haiku-20240307-v1:0',
      timestamp: '2026-12-16T18:00:00Z'
    }));
    spy.listDocuments.and.returnValue(of([]));

    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [{ provide: DocumentService, useValue: spy }]
    }).compileComponents();

    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('h1')?.textContent).toContain('Bedrock Document Vault');
    expect(compiled.textContent).toContain('anthropic.claude-3-haiku-20240307-v1:0');
  });
});
