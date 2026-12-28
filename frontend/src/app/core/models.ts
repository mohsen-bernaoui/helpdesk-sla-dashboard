export type Priority = 'URGENT' | 'HIGH' | 'MEDIUM' | 'LOW';
export type Status = 'OPEN' | 'IN_PROGRESS' | 'WAITING_ON_CUSTOMER' | 'RESOLVED' | 'CLOSED';
export type SlaState = 'ON_TRACK' | 'AT_RISK' | 'BREACHED';
export type StatusFilter = Status | 'ACTIVE' | 'ALL';

export const PRIORITIES: Priority[] = ['URGENT', 'HIGH', 'MEDIUM', 'LOW'];

export const PRIORITY_LABEL: Record<Priority, string> = {
  URGENT: 'Urgent',
  HIGH: 'High',
  MEDIUM: 'Medium',
  LOW: 'Low',
};

export const STATUS_LABEL: Record<Status, string> = {
  OPEN: 'Open',
  IN_PROGRESS: 'In progress',
  WAITING_ON_CUSTOMER: 'Waiting on customer',
  RESOLVED: 'Resolved',
  CLOSED: 'Closed',
};

export interface Me {
  id: number;
  username: string;
  displayName: string;
  role: 'AGENT' | 'SUPERVISOR';
  teamId: number | null;
  teamName: string | null;
  available: boolean;
}

export interface Session {
  token: string;
  expiresAt: string;
  user: Me;
}

export interface TicketSummary {
  id: number;
  version: number;
  subject: string;
  customerName: string;
  priority: Priority;
  status: Status;
  slaState: SlaState;
  category: string;
  teamId: number;
  team: string;
  assigneeId: number | null;
  assignee: string | null;
  createdAt: string;
  firstResponseDueAt: string;
  firstRespondedAt: string | null;
  resolutionDueAt: string;
  pausedAt: string | null;
  resolvedAt: string | null;
}

export interface TicketDetail {
  ticket: TicketSummary;
  description: string;
  customerEmail: string;
  allowedStatuses: Status[];
  comments: {
    id: number;
    author: string;
    body: string;
    internal: boolean;
    fromCustomer: boolean;
    createdAt: string;
  }[];
  /** Makes the private link the customer follows the ticket on. */
  customerToken: string;
  history: { id: number; actor: string; detail: string; createdAt: string }[];
  /** Present once the ticket has been resolved. The token makes the customer's link. */
  rating: {
    token: string;
    score: number | null;
    comment: string | null;
    ratedAt: string | null;
  } | null;
}

export interface Queue {
  items: TicketSummary[];
  page: number;
  size: number;
  total: number;
}

export interface Alert {
  ticketId: number;
  subject: string;
  clock: 'FIRST_RESPONSE' | 'RESOLUTION';
  level: 'AT_RISK' | 'BREACHED';
  raisedAt: string;
}

export interface Dashboard {
  open: number;
  atRisk: number;
  breached: number;
  unassigned: number;
  resolvedLastWeek: number;
  metPercent: number | null;
  byPriority: { priority: Priority; tickets: number }[];
  /** Average score out of 5 over 30 days; null when nobody has answered. */
  rating: number | null;
  ratings: number;
}

export interface DemoAccount {
  label: string;
  name: string;
  username: string;
  password: string;
}

export interface SlaDay {
  date: string;
  met: number;
  missed: number;
}

export interface SlaPolicy {
  priority: Priority;
  firstResponseMinutes: number;
  resolutionMinutes: number;
}

export interface Category {
  id: number;
  name: string;
  team: string;
}

/** What the wording of a new ticket points to. Each part is null when nothing stands out. */
export interface Suggestion {
  categoryId: number | null;
  category: string | null;
  priority: Priority | null;
}

export interface SimilarTicket {
  id: number;
  subject: string;
  category: string;
}

export interface Agent {
  id: number;
  displayName: string;
  teamId: number;
  available: boolean;
}
