import { useState, type KeyboardEvent } from 'react'
import { PlusIcon, XIcon } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'

interface Props {
  id: string
  value: string[]
  onChange: (labels: string[]) => void
  /** Labels already used on the unit, offered while typing. */
  suggestions: string[]
  disabled?: boolean
}

/** Several labels of an owner use: choose a known one or type a new one (spec bookings, „Labels of owner uses“). */
export function LabelPicker({ id, value, onChange, suggestions, disabled }: Props) {
  const [text, setText] = useState('')
  const has = (name: string) => value.some((v) => v.toLowerCase() === name.toLowerCase())

  function add(raw: string) {
    const name = raw.trim()
    if (!name) return
    // A known label in another spelling is taken as it is stored.
    const known = suggestions.find((s) => s.toLowerCase() === name.toLowerCase()) ?? name
    if (!has(known)) onChange([...value, known.slice(0, 64)])
    setText('')
  }

  function key(e: KeyboardEvent<HTMLInputElement>) {
    if (e.key === 'Enter' || e.key === ',') {
      e.preventDefault()
      add(text)
    }
  }

  const offered = suggestions.filter((s) => !has(s))

  return (
    <div className="space-y-2">
      {value.length > 0 && (
        <ul className="flex flex-wrap gap-1.5" aria-label="Gewählte Labels">
          {value.map((label) => (
            <li key={label}>
              <Badge variant="secondary" className="gap-1 pr-1">
                {label}
                {!disabled && (
                  <button type="button" className="rounded-sm hover:bg-muted" aria-label={`${label} entfernen`} onClick={() => onChange(value.filter((v) => v !== label))}>
                    <XIcon className="size-3" />
                  </button>
                )}
              </Badge>
            </li>
          ))}
        </ul>
      )}
      {!disabled && (
        <>
          <div className="flex gap-2">
            <Input id={id} value={text} onChange={(e) => setText(e.target.value)} onKeyDown={key} placeholder="Name eingeben" maxLength={64} autoComplete="off" />
            <Button type="button" variant="outline" size="icon" aria-label="Label hinzufügen" disabled={!text.trim()} onClick={() => add(text)}>
              <PlusIcon />
            </Button>
          </div>
          {offered.length > 0 && (
            <div className="flex flex-wrap gap-1.5" aria-label="Bekannte Labels">
              {offered
                .filter((s) => !text.trim() || s.toLowerCase().includes(text.trim().toLowerCase()))
                .map((s) => (
                  <Button key={s} type="button" variant="outline" size="sm" className="h-7" onClick={() => add(s)}>
                    <PlusIcon className="size-3" />
                    {s}
                  </Button>
                ))}
            </div>
          )}
        </>
      )}
    </div>
  )
}
