import type { TopUp } from '@jaypay/api/money'
import type { MadePayment } from '@jaypay/api/payment'
import type { Remittance } from '@jaypay/api/remittance'
import { Card } from '@jaypay/ui/Card'
import { ErrorNotice } from '@jaypay/ui/ErrorNotice'
import { formatDateTime, formatWon } from '@jaypay/ui/format'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { findTopUps } from '../api/money'
import { findPayments } from '../api/payment'
import { findRemittances, toMembership } from '../api/remittance'
import { useMemberNames } from '../names'
import { useMember } from '../session'

const shown = 50

type Outcome = { label: string; tone: 'ok' | 'warn' | 'error' }

const done: Outcome = { label: 'Done', tone: 'ok' }
const inProgress: Outcome = { label: 'In progress', tone: 'warn' }
const declined: Outcome = { label: 'Declined', tone: 'error' }

const topUpOutcomes: Record<TopUp['status'], Outcome> = {
  PENDING: inProgress,
  SUCCEEDED: done,
  FAILED: { label: 'Failed', tone: 'error' },
  ROLLBACK_UNCONFIRMED: { label: 'Failed', tone: 'error' },
}

const remittanceOutcomes: Record<Remittance['remittanceStatus'], Outcome> = {
  REQUESTED: inProgress,
  DEBITED: inProgress,
  TRANSFERRING: inProgress,
  REFUNDING: inProgress,
  COMPLETED: done,
  FAILED: declined,
  REFUNDED: { label: 'Returned to your wallet', tone: 'error' },
}

const paymentOutcomes: Record<MadePayment['paymentStatus'], Outcome> = {
  REQUESTED: inProgress,
  PAID: done,
  SETTLED: done,
  FAILED: declined,
}

type Entry = { key: string; at: string | number; title: string; amount: number; incoming: boolean; outcome: Outcome }

type NameOf = (membershipId: string) => string

function topUpEntry(topUp: TopUp): Entry {
  return {
    key: `top-up-${topUp.requestId}`,
    at: topUp.requestedAt,
    title: 'Added money',
    amount: topUp.amount,
    incoming: true,
    outcome: topUpOutcomes[topUp.status],
  }
}

function remittanceEntry(remittance: Remittance, membershipId: string, nameOf: NameOf): Entry {
  const incoming = remittance.fromMembershipId !== membershipId
  const title = incoming
    ? `Received from ${nameOf(remittance.fromMembershipId)}`
    : remittance.remittanceType === toMembership
      ? `Sent to ${nameOf(remittance.toMembershipId ?? '')}`
      : `Sent to ${remittance.toBankName ?? ''} ${remittance.toBankAccountNumber ?? ''}`
  return {
    key: `remittance-${remittance.remittanceId}`,
    at: remittance.requestedAt,
    title,
    amount: remittance.amount,
    incoming,
    outcome: remittanceOutcomes[remittance.remittanceStatus],
  }
}

function paymentEntry(payment: MadePayment, nameOf: NameOf): Entry {
  return {
    key: `payment-${String(payment.paymentId)}`,
    at: payment.requestedAt,
    title: `Paid ${nameOf(payment.franchiseId)}`,
    amount: payment.requestPrice,
    incoming: false,
    outcome: paymentOutcomes[payment.paymentStatus],
  }
}

function counterparties(membershipId: string, remittances: readonly Remittance[], payments: readonly MadePayment[]) {
  return [
    ...remittances.map((remittance) =>
      remittance.fromMembershipId === membershipId ? remittance.toMembershipId : remittance.fromMembershipId,
    ),
    ...payments.map((payment) => payment.franchiseId),
  ].filter((id): id is string => typeof id === 'string')
}

function newestFirst(entries: Entry[]) {
  return entries.sort((a, b) => new Date(b.at).getTime() - new Date(a.at).getTime()).slice(0, shown)
}

function EntryRow({ entry }: { entry: Entry }) {
  return (
    <li className="history-entry">
      <div>
        <p className="history-title">{entry.title}</p>
        <p className="muted history-time">{formatDateTime(entry.at)}</p>
      </div>
      <div className="history-side">
        <p className={entry.incoming ? 'history-amount history-in' : 'history-amount'}>
          {entry.incoming ? '+' : '-'}
          {formatWon(entry.amount)}
        </p>
        <span className={`badge badge-${entry.outcome.tone}`}>{entry.outcome.label}</span>
      </div>
    </li>
  )
}

export function History() {
  const { membershipId } = useMember()
  const topUps = useQuery({ queryKey: ['top-ups', membershipId], queryFn: () => findTopUps(membershipId) })
  const remittances = useQuery({ queryKey: ['remittances', membershipId], queryFn: () => findRemittances(membershipId) })
  const payments = useQuery({ queryKey: ['payments', membershipId], queryFn: () => findPayments(membershipId) })
  const nameOf = useMemberNames(counterparties(membershipId, remittances.data ?? [], payments.data ?? []))
  const sources = [topUps, remittances, payments]
  const loading = sources.some((source) => source.isPending)
  const entries = loading
    ? []
    : newestFirst([
        ...(topUps.data ?? []).map(topUpEntry),
        ...(remittances.data ?? []).map((remittance) => remittanceEntry(remittance, membershipId, nameOf)),
        ...(payments.data ?? []).map((payment) => paymentEntry(payment, nameOf)),
      ])
  const failed = sources.some((source) => source.isError)
  return (
    <>
      <h1>History</h1>
      <Card title="Your history">
        {loading ? <p className="muted">Loading...</p> : null}
        {sources.map((source, index) => (
          <ErrorNotice key={index} error={source.error} />
        ))}
        {!loading && !failed && entries.length === 0 ? (
          <p className="muted">
            Nothing has happened in your wallet yet. <Link to="/">Add money</Link>, then send it or pay a merchant.
          </p>
        ) : null}
        {entries.length > 0 ? (
          <ul className="history">
            {entries.map((entry) => (
              <EntryRow key={entry.key} entry={entry} />
            ))}
          </ul>
        ) : null}
      </Card>
    </>
  )
}
