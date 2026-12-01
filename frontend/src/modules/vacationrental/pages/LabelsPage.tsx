import { useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { MergeIcon, PencilIcon, Trash2Icon } from 'lucide-react'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { ConfirmButton } from '@/components/ConfirmButton'
import { FormError } from '@/components/FormError'
import { PageHeader } from '@/components/PageHeader'
import { api } from '@/lib/api'
import { errorMessage } from '@/lib/errors'
import { unitLabel, useRentalUnits } from '../api'

interface ManagedLabel {
  id: number
  name: string
  ownerUses: number
  nights: number
}

interface Labels {
  labels: ManagedLabel[]
  canEdit: boolean
}

type DialogState = { kind: 'rename' | 'merge'; label: ManagedLabel } | null

const url = (unitId: number) => `/api/vacationrental/units/${unitId}/owner-labels/manage`

function uses(n: number) {
  return `${n} ${n === 1 ? 'Eigenbelegung' : 'Eigenbelegungen'}`
}

/** „Labels“: rename, merge and delete the owner-use labels of a unit (spec bookings, „Manage owner-use labels“). */
export function LabelsPage() {
  const [params, setParams] = useSearchParams()
  const { data: units = [] } = useRentalUnits()
  const unitId = params.get('unitId') ? Number(params.get('unitId')) : (units[0]?.id ?? null)
  const queryClient = useQueryClient()
  const { data, isLoading } = useQuery({
    queryKey: ['vacationrental', 'labels', unitId],
    queryFn: () => api<Labels>(url(unitId!)),
    enabled: unitId !== null,
  })
  const [dialog, setDialog] = useState<DialogState>(null)

  // Bookings, the calendar and the label picker show the new names.
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['vacationrental'] })
  const remove = useMutation({
    mutationFn: (label: ManagedLabel) => api<Labels>(`${url(unitId!)}/${label.id}`, { method: 'DELETE' }),
    onSuccess: async () => {
      await refresh()
      toast.success('Label gelöscht.')
    },
    onError: (err) => toast.error(errorMessage(err)),
  })

  return (
    <>
      <PageHeader title="Labels" description="Wer bei Eigenbelegungen da war: Namen vereinheitlichen, zusammenführen oder löschen." />
      <div className="mb-4 w-72 max-w-full space-y-1">
        <Label htmlFor="lb-unit" className="text-xs text-muted-foreground">
          Einheit
        </Label>
        <Select value={unitId === null ? '' : String(unitId)} onValueChange={(v) => setParams({ unitId: v }, { replace: true })}>
          <SelectTrigger id="lb-unit" className="w-full">
            <SelectValue placeholder="Einheit wählen" />
          </SelectTrigger>
          <SelectContent>
            {units.map((u) => (
              <SelectItem key={u.id} value={String(u.id)}>
                {unitLabel(u)}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      </div>
      {isLoading || !data ? null : data.labels.length === 0 ? (
        <p className="text-sm text-muted-foreground">Noch keine Labels. Labels entstehen an einer Eigenbelegung unter „Wer war da?“.</p>
      ) : (
        <div className="rounded-lg border">
          <Table aria-label="Labels">
            <TableHeader>
              <TableRow>
                <TableHead>Label</TableHead>
                <TableHead className="text-right">Eigenbelegungen</TableHead>
                <TableHead className="text-right">Nächte</TableHead>
                {data.canEdit && <TableHead className="w-32" />}
              </TableRow>
            </TableHeader>
            <TableBody>
              {data.labels.map((l) => (
                <TableRow key={l.id}>
                  <TableCell className="font-medium break-words">{l.name}</TableCell>
                  <TableCell className="text-right tabular-nums">{l.ownerUses}</TableCell>
                  <TableCell className="text-right tabular-nums">{l.nights}</TableCell>
                  {data.canEdit && (
                    <TableCell className="text-right whitespace-nowrap">
                      <Button variant="ghost" size="icon" aria-label={`${l.name} umbenennen`} onClick={() => setDialog({ kind: 'rename', label: l })}>
                        <PencilIcon />
                      </Button>
                      {data.labels.length > 1 && (
                        <Button variant="ghost" size="icon" aria-label={`${l.name} zusammenführen`} onClick={() => setDialog({ kind: 'merge', label: l })}>
                          <MergeIcon />
                        </Button>
                      )}
                      <ConfirmButton variant="ghost" question={`${l.name} von ${uses(l.ownerUses)} entfernen?`} disabled={remove.isPending} onConfirm={() => remove.mutate(l)}>
                        <Trash2Icon />
                        <span className="sr-only">{l.name} löschen</span>
                      </ConfirmButton>
                    </TableCell>
                  )}
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </div>
      )}
      {dialog && unitId !== null && data && (
        <LabelDialog state={dialog} unitId={unitId} labels={data.labels} onDone={refresh} onClose={() => setDialog(null)} />
      )}
    </>
  )
}

interface DialogProps {
  state: NonNullable<DialogState>
  unitId: number
  labels: ManagedLabel[]
  onDone: () => Promise<unknown>
  onClose: () => void
}

function LabelDialog({ state, unitId, labels, onDone, onClose }: DialogProps) {
  const { kind, label } = state
  const [name, setName] = useState(label.name)
  const [target, setTarget] = useState('')
  const [error, setError] = useState<string | null>(null)
  const others = labels.filter((l) => l.id !== label.id)

  const save = useMutation({
    mutationFn: () =>
      kind === 'rename'
        ? api<Labels>(`${url(unitId)}/${label.id}`, { method: 'PUT', json: { name } })
        : api<Labels>(`${url(unitId)}/${label.id}/merge`, { json: { targetId: Number(target) } }),
    onSuccess: async () => {
      await onDone()
      toast.success(kind === 'rename' ? 'Label umbenannt.' : 'Labels zusammengeführt.')
      onClose()
    },
    onError: (err) => setError(errorMessage(err)),
  })

  function submit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    save.mutate()
  }

  const chosen = others.find((o) => String(o.id) === target)
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-md">
        <form onSubmit={submit} className="space-y-4">
          <DialogHeader>
            <DialogTitle>{kind === 'rename' ? 'Label umbenennen' : 'Labels zusammenführen'}</DialogTitle>
            <DialogDescription>
              {kind === 'rename'
                ? `Der neue Name gilt für ${uses(label.ownerUses)}.`
                : `„${label.name}“ verschwindet; seine ${uses(label.ownerUses)} bekommen das gewählte Label.`}
            </DialogDescription>
          </DialogHeader>
          {kind === 'rename' ? (
            <div className="space-y-2">
              <Label htmlFor="lb-name">Name</Label>
              <Input id="lb-name" value={name} onChange={(e) => setName(e.target.value)} maxLength={64} required />
            </div>
          ) : (
            <div className="space-y-2">
              <Label htmlFor="lb-target">Zusammenführen mit</Label>
              <Select value={target} onValueChange={setTarget}>
                <SelectTrigger id="lb-target" className="w-full">
                  <SelectValue placeholder="Label wählen" />
                </SelectTrigger>
                <SelectContent>
                  {others.map((o) => (
                    <SelectItem key={o.id} value={String(o.id)}>
                      {o.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
              {chosen && <p className="text-sm text-muted-foreground">Danach: „{chosen.name}“ statt „{label.name}“.</p>}
            </div>
          )}
          <FormError message={error} />
          <DialogFooter>
            <Button type="button" variant="outline" onClick={onClose}>
              Abbrechen
            </Button>
            <Button type="submit" disabled={save.isPending || (kind === 'merge' && !target)}>
              {kind === 'rename' ? 'Speichern' : 'Zusammenführen'}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
