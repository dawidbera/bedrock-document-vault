export type SummaryStatus = 'PENDING' | 'PROCESSING' | 'SUMMARIZED' | 'FAILED';

export interface VaultDocument {
  id: string;
  filename: string;
  contentType: string;
  fileSize: number;
  s3Bucket: string;
  s3Key: string;
  aiSummary: string | null;
  aiTags: string[];
  summaryStatus: SummaryStatus;
  errorMessage: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface HealthInfo {
  status: string;
  service: string;
  s3Bucket: string;
  bedrockModelId: string;
  timestamp: string;
}
