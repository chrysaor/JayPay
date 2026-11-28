import { call, postJson } from '@jaypay/api/client'
import { paymentSchema } from '@jaypay/api/payment'
import { z } from 'zod'

const madePaymentSchema = paymentSchema.extend({ requestedAt: z.union([z.string(), z.number()]) })

export type MadePayment = z.output<typeof madePaymentSchema>

export type NewPayment = {
  requestId: string
  requestMembershipId: string
  franchiseId: string
  requestPrice: number
}

export function findPayments(membershipId: string) {
  return call('payment', `/payment/history/${encodeURIComponent(membershipId)}`, z.array(madePaymentSchema))
}

export function requestPayment(input: NewPayment) {
  return call('payment', '/payment/request', paymentSchema, postJson(input))
}
