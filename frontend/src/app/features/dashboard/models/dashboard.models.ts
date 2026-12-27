export type ServiceCode = 'MED' | 'SUR' | 'PED';
export type Freshness = 'CURRENT' | 'STALE' | 'UNAVAILABLE';
export type MovementType = 'INITIAL_STATE' | 'ADMISSION' | 'DISCHARGE';

export interface ServiceState {
  serviceCode: ServiceCode;
  stateVersion: number;
  updatedAt: string | null;
  freshness: Freshness;
  physicalBeds: number;
  openedBeds: number | null;
  occupiedBeds: number | null;
  availableBeds: number | null;
  occupancyRate: number | null;
  lastSequence: number;
  pendingRequests: number | null;
}

export interface DashboardResponse {
  generatedAt: string;
  services: ServiceState[];
  from: string;
  to: string;
  admissions: number;
  discharges: number;
}

export interface HistoryEntry {
  eventId: string;
  eventType: MovementType;
  serviceCode: ServiceCode;
  occurredAt: string;
  appliedAt: string;
  stateVersion: number;
}

export interface OccupancySeries {
  labels: string[];
  services: Record<ServiceCode, number[]>;
}

export interface Forecast {
  forecastId: string;
  serviceCode: ServiceCode;
  asOf: string;
  generatedAt: string;
  modelVersion: string;
  inferenceRunId: string;
  estimates: { horizonMinutes: number; occupiedBeds: number }[];
}

export const SERVICE_LABELS: Record<ServiceCode, string> = {
  MED: 'Médecine',
  SUR: 'Chirurgie',
  PED: 'Pédiatrie',
};
