import { DashboardResponse, HistoryEntry, OccupancySeries } from '../models/dashboard.models';

export const DASHBOARD_FIXTURE: DashboardResponse = {
  generatedAt: '2026-12-13T14:32:08Z',
  from: '2026-12-13T00:00:00Z',
  to: '2026-12-14T00:00:00Z',
  admissions: 18,
  discharges: 12,
  services: [
    { serviceCode: 'MED', stateVersion: 1042, updatedAt: '2026-12-13T14:32:08Z', freshness: 'CURRENT', physicalBeds: 35, openedBeds: 30, occupiedBeds: 27, availableBeds: 3, occupancyRate: 90, lastSequence: 1042, pendingRequests: null },
    { serviceCode: 'SUR', stateVersion: 876, updatedAt: '2026-12-13T14:31:51Z', freshness: 'CURRENT', physicalBeds: 30, openedBeds: 28, occupiedBeds: 21, availableBeds: 7, occupancyRate: 75, lastSequence: 876, pendingRequests: null },
    { serviceCode: 'PED', stateVersion: 624, updatedAt: '2026-12-13T14:31:29Z', freshness: 'CURRENT', physicalBeds: 25, openedBeds: 24, occupiedBeds: 16, availableBeds: 8, occupancyRate: 66.7, lastSequence: 624, pendingRequests: null },
  ],
};

export const OCCUPANCY_FIXTURE: OccupancySeries = {
  labels: ['08:00', '09:00', '10:00', '11:00', '12:00', '13:00', '14:00'],
  services: {
    MED: [18, 19, 21, 22, 24, 26, 27],
    SUR: [15, 16, 17, 17, 19, 20, 21],
    PED: [11, 12, 12, 13, 14, 15, 16],
  },
};

export const RECENT_EVENTS_FIXTURE: HistoryEntry[] = [
  { eventId: '10000000-0000-4000-8000-000000001042', eventType: 'ADMISSION', serviceCode: 'MED', occurredAt: '2026-12-13T14:32:06Z', appliedAt: '2026-12-13T14:32:08Z', stateVersion: 1042 },
  { eventId: '10000000-0000-4000-8000-000000000876', eventType: 'DISCHARGE', serviceCode: 'SUR', occurredAt: '2026-12-13T14:31:49Z', appliedAt: '2026-12-13T14:31:51Z', stateVersion: 876 },
  { eventId: '10000000-0000-4000-8000-000000000624', eventType: 'ADMISSION', serviceCode: 'PED', occurredAt: '2026-12-13T14:31:27Z', appliedAt: '2026-12-13T14:31:29Z', stateVersion: 624 },
  { eventId: '10000000-0000-4000-8000-000000001041', eventType: 'DISCHARGE', serviceCode: 'MED', occurredAt: '2026-12-13T14:30:18Z', appliedAt: '2026-12-13T14:30:20Z', stateVersion: 1041 },
];
