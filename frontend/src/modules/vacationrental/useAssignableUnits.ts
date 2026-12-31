import { useQuery } from '@tanstack/react-query'
import type { MailInboxItem } from '@/app/types'
import { api } from '@/lib/api'
import { useRentalUnits } from './api'

/**
 * Units that can be assigned to the mails. In a shared mailbox the user who set it up must be able to edit the unit
 * too, because mails are processed with their rights; the server knows which units that leaves.
 */
export function useAssignableUnits(mails: MailInboxItem[]) {
  const { data: units = [] } = useRentalUnits()
  // One mail stands for its mailbox: all of its mails belong to the same user.
  const byMailbox = new Map(mails.map((m) => [m.mailboxId, m.id]))
  const ids = [...byMailbox.values()].sort((a, b) => a - b)
  const { data: assignable = [] } = useQuery({
    queryKey: ['vacationrental', 'assignable-units', ids],
    queryFn: () => api<number[]>(`/api/vacationrental/mail/assignable-units?mailIds=${ids.join(',')}`),
    enabled: ids.length > 0,
  })
  return units.filter((u) => !u.archived && assignable.includes(u.id))
}
