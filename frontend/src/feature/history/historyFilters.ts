import type { operations } from '../../api/schema';

/** The query of the history: each filter given narrows it. */
export type HistoryQuery = NonNullable<operations['getHistory']['parameters']['query']>;

/** The filters as typed: an empty text is no filter. */
export interface HistoryFilters {
  from: string;
  to: string;
  subject: '' | NonNullable<HistoryQuery['subject']>;
  customer: string;
  action: '' | NonNullable<HistoryQuery['action']>;
  sync: '' | NonNullable<HistoryQuery['sync']>;
  by: string;
}

export const NO_FILTERS: HistoryFilters = {
  from: '',
  to: '',
  subject: '',
  customer: '',
  action: '',
  sync: '',
  by: '',
};

export const SUBJECTS = ['customer', 'appointment'] as const;
export const ACTIONS = ['create', 'update', 'move', 'delete'] as const;
export const SYNCS = ['succeeded', 'failed', 'none'] as const;

/** The query that asks for the filters, without the empty ones; with [customerDeleted], for no name. */
export function historyQuery(filters: HistoryFilters, customerDeleted = false): HistoryQuery {
  const query: HistoryQuery = {};
  if (filters.from !== '') query.from = filters.from;
  if (filters.to !== '') query.to = filters.to;
  if (filters.subject !== '') query.subject = filters.subject;
  if (customerDeleted) query.customerDeleted = true;
  else if (filters.customer.trim() !== '') query.customer = filters.customer.trim();
  if (filters.action !== '') query.action = filters.action;
  if (filters.sync !== '') query.sync = filters.sync;
  if (filters.by.trim() !== '') query.by = filters.by.trim();
  return query;
}
