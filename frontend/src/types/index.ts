export type RoleName =
  | 'SUPER_ADMIN'
  | 'TRANSPORT_MANAGER'
  | 'TRANSPORT_SUPERVISOR'
  | 'ACCOUNTING'
  | 'DRIVER'
  | 'BUS_SUPERVISOR'
  | 'STUDENT'
  | 'EMPLOYEE'
  | 'ICT_ADMIN';

export interface User {
  id: string;
  email: string;
  displayName: string;
  roles: RoleName[];
  permissions: string[];
}

export interface AuthSession {
  accessToken: string;
  expiresInSeconds: number;
  user?: User;
}

export interface FieldError {
  field: string;
  message: string;
}

export interface ApiErrorEnvelope {
  success: false;
  code: string;
  message: string;
  timestamp?: string;
  traceId?: string;
  errors?: FieldError[];
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Faculty {
  id: string;
  code: string;
  name: string;
  active: boolean;
}

export interface Department {
  id: string;
  code: string;
  name: string;
  active: boolean;
}

export interface Student {
  id: string;
  studentNumber: string;
  fullName: string;
  facultyId: string;
  mobile: string;
  email: string;
  active: boolean;
}

export interface Employee {
  id: string;
  employeeNumber: string;
  fullName: string;
  departmentId: string;
  departmentName?: string;
  mobile: string;
  email: string;
  transportEligible: boolean;
  active: boolean;
}

export interface Driver {
  id: string;
  driverNumber: string;
  fullName: string;
  licenseNumber: string;
  mobile: string;
  email: string;
  active: boolean;
}

export type BusStatus = 'AVAILABLE' | 'ASSIGNED' | 'ON_TRIP' | 'MAINTENANCE' | 'OUT_OF_SERVICE';

export const BUS_STATUSES: BusStatus[] = [
  'AVAILABLE',
  'ASSIGNED',
  'ON_TRIP',
  'MAINTENANCE',
  'OUT_OF_SERVICE',
];

export interface Bus {
  id: string;
  busNumber: string;
  plateNumber: string;
  capacity: number;
  status: BusStatus;
  driverId?: string;
  backupDriverId?: string;
  gpsDeviceId?: string;
  active: boolean;
}

export type RouteDirection =
  | 'MORNING_TO_UNIVERSITY'
  | 'RETURN_FROM_UNIVERSITY'
  | 'BIDIRECTIONAL';

export const ROUTE_DIRECTIONS: RouteDirection[] = [
  'MORNING_TO_UNIVERSITY',
  'RETURN_FROM_UNIVERSITY',
  'BIDIRECTIONAL',
];

export interface BusRoute {
  id: string;
  routeCode: string;
  routeName: string;
  description?: string;
  origin: string;
  destination: string;
  arrivalTime: string;
  durationMinutes: number;
  direction: RouteDirection;
  active: boolean;
}

export interface RouteStop {
  id: string;
  stopName: string;
  address?: string;
  latitude: number;
  longitude: number;
  sequence: number;
  expectedPickupTime: string;
  active: boolean;
}

export interface SubscriptionPeriod {
  id: string;
  name: string;
  startDate: string;
  endDate: string;
  active: boolean;
}

export type ApplicationStatus =
  | 'PENDING_TRANSPORT_REVIEW'
  | 'APPROVED'
  | 'REJECTED'
  | 'WAITLISTED';

export const APPLICATION_STATUSES: ApplicationStatus[] = [
  'PENDING_TRANSPORT_REVIEW',
  'APPROVED',
  'REJECTED',
  'WAITLISTED',
];

export interface TransportApplication {
  id: string;
  studentId?: string;
  studentName?: string;
  applicantName?: string;
  periodId: string;
  periodName?: string;
  routeId: string;
  routeName?: string;
  pickupPointId?: string;
  pickupPointName?: string;
  customPickupRequested: boolean;
  customLocation?: string;
  customAddress?: string;
  notes?: string;
  mobile?: string;
  status: ApplicationStatus;
  rejectionReason?: string;
  createdAt?: string;
}

export type SubscriptionStatus =
  | 'PENDING_PAYMENT'
  | 'PAYMENT_PENDING_VERIFICATION'
  | 'PAID'
  | 'ACTIVE'
  | 'EXPIRED'
  | 'CANCELLED'
  | 'SUSPENDED'
  | 'WAITING_LIST';

export const SUBSCRIPTION_STATUSES: SubscriptionStatus[] = [
  'PENDING_PAYMENT',
  'PAYMENT_PENDING_VERIFICATION',
  'PAID',
  'ACTIVE',
  'EXPIRED',
  'CANCELLED',
  'SUSPENDED',
  'WAITING_LIST',
];

export interface Subscription {
  id: string;
  studentId?: string;
  studentName?: string;
  subscriberName?: string;
  routeId: string;
  routeName?: string;
  periodId?: string;
  periodName?: string;
  busId?: string;
  busNumber?: string;
  pickupPointId?: string;
  pickupPointName?: string;
  seatNumber?: string;
  status: SubscriptionStatus;
  reason?: string;
}

export type PaymentStatus = 'UNVERIFIED' | 'PAID' | 'REJECTED' | 'REFUNDED';

export const PAYMENT_STATUSES: PaymentStatus[] = ['UNVERIFIED', 'PAID', 'REJECTED', 'REFUNDED'];

export interface Payment {
  id: string;
  studentId?: string;
  studentName?: string;
  payerName?: string;
  amount: number;
  currency?: string;
  reference?: string;
  notes?: string;
  expectedAmount?: number;
  status: PaymentStatus;
  createdAt?: string;
}

export interface RouteFee {
  id: string;
  routeId: string;
  routeCode: string;
  routeName: string;
  periodId: string;
  periodName: string;
  amount: number;
  currency: string;
  active: boolean;
}

export interface LiveBus {
  busId: string;
  busNumber: string;
  routeCode?: string;
  routeName?: string;
  driverName?: string;
  tripId?: string;
  tripStatus?: string;
  latitude: number;
  longitude: number;
  speedKph?: number;
  heading?: number;
  recordedAt: string;
  stale: boolean;
}

export interface BusPosition extends LiveBus {
  busId: string;
  busNumber: string;
}

export interface TrailPoint {
  latitude: number;
  longitude: number;
  speedKph?: number;
  recordedAt: string;
}

export interface StopEta {
  stopId: string;
  stopName: string;
  sequence: number;
  etaMinutes?: number;
  confidence: 'HIGH' | 'MEDIUM' | 'LOW';
}

export interface EtaResult {
  tripId: string;
  busId: string;
  fixAt?: string;
  stale: boolean;
  speedKmh: number;
  measuredSpeed: boolean;
  stops: StopEta[];
}

export type TripStatus =
  | 'SCHEDULED'
  | 'BOARDING'
  | 'IN_PROGRESS'
  | 'ARRIVED'
  | 'COMPLETED'
  | 'CANCELLED';

export const TRIP_STATUSES: TripStatus[] = [
  'SCHEDULED',
  'BOARDING',
  'IN_PROGRESS',
  'ARRIVED',
  'COMPLETED',
  'CANCELLED',
];

export type TripDirection = 'MORNING_TO_UNIVERSITY' | 'RETURN_FROM_UNIVERSITY';

export const TRIP_DIRECTIONS: TripDirection[] = [
  'MORNING_TO_UNIVERSITY',
  'RETURN_FROM_UNIVERSITY',
];

export interface Trip {
  id: string;
  routeId: string;
  routeCode: string;
  routeName: string;
  busId: string;
  busNumber: string;
  capacity: number;
  driverId?: string;
  driverName?: string;
  tripDate: string;
  direction: TripDirection;
  scheduledStart: string;
  actualStart?: string;
  actualEnd?: string;
  status: TripStatus;
  cancelReason?: string;
  cancelNote?: string;
  passengerCount: number;
}

export type QrStatus = 'ACTIVE' | 'REVOKED' | 'REPLACED' | 'EXPIRED';

export interface QrCredentialMeta {
  id: string;
  subscriptionId: string;
  studentName: string;
  routeCode: string;
  periodName: string;
  tokenPrefix: string;
  qrImageDataUrl?: string;
  status: QrStatus;
  issuedAt: string;
  expiresAt?: string;
  revokedAt?: string;
  revokedReason?: string;
}

export interface QrIssueResult extends QrCredentialMeta {
  rawToken: string;
  qrImageDataUrl: string;
}

export interface ScanResult {
  result: 'APPROVED' | 'DENIED';
  denialCode?: string;
  tripId: string;
  direction: TripDirection;
  boardedAt: string;
  boardingId: string;
  passengerType?: 'STUDENT' | 'EMPLOYEE';
  passengerName?: string;
  reference?: string;
}

export interface BoardingRow {
  boardingId: string;
  result: 'APPROVED' | 'DENIED';
  denialCode?: string;
  direction: TripDirection;
  boardedAt: string;
  passengerType?: 'STUDENT' | 'EMPLOYEE';
  passengerName?: string;
  reference?: string;
  scannedBy?: string;
}

export type WaitingListStatus = 'WAITING' | 'OFFERED' | 'ALLOCATED' | 'CANCELLED' | 'DECLINED';

export interface WaitingListEntry {
  id: string;
  student?: { id: string; fullName: string; studentNumber: string };
  route?: { id: string; routeCode: string };
  subscriptionPeriod?: { id: string; name: string };
  pickupPoint?: { id: string; stopName: string };
  requestedAt: string;
  priority: number;
  position: number;
  status: WaitingListStatus;
  offeredAt?: string;
  resolvedAt?: string;
}

export interface AllocationResult {
  routeId: string;
  periodId: string;
  capacity: number;
  activeCount: number;
  busAssigned: number;
  movedToWaiting: string[];
}

export interface ReplayResult {
  routeId: string;
  periodId: string;
  capacity: number;
  activeCount: number;
  promotedSubscriptionIds: string[];
}

export interface DashboardSummary {
  totalBuses: number;
  activeBuses: number;
  tripsToday: number;
  activeSubscriptions: number;
  studentsSubscribed: number;
  employeesRiding: number;
  waitingListSize: number;
  occupiedSeats: number;
  availableSeats: number;
  pendingApplications: number;
  pendingPayments: number;
  boardingToday: number;
}

export interface AppUser {
  id: string;
  email: string;
  displayName: string;
  roles: RoleName[];
  enabled: boolean;
}

export interface AuditEntry {
  id: string;
  userId?: string;
  userEmail?: string;
  actor?: string;
  entityType?: string;
  entityId?: string;
  action?: string;
  details?: string;
  timestamp?: string;
  createdAt?: string;
}

export interface Setting {
  key: string;
  value: string;
  description?: string;
}
