export interface ReceivedEvent {
  eventId: string | null;
  traceId: string | null;
  sourceId: string | null;
  serviceCode: string | null;
  sequence: number | null;
  eventType: string | null;
  occurredAt: string | null;
  receivedAt: string;
  validationStatus: 'ACCEPTED' | 'REJECTED';
  rawMessage: string;
  payload: unknown;
  validationErrors: string[];
}

export interface ReceivedEventPage {
  items: ReceivedEvent[];
  page: number;
  size: number;
  totalItems: number;
}
