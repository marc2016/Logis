import { useState } from 'react'
import { Label } from '@/components/ui/label'
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '@/components/ui/select'
import { DocumentList } from '@/components/DocumentList'
import { atLeast, UNIT_DOCUMENT_CATEGORIES, UNIT_DOCUMENT_TYPE, type Property } from './api'

/** „Dokumente“ of the units of a property, per chosen unit for multi-unit properties (spec properties). */
export function UnitDocuments({ property }: { property: Property }) {
  const units = property.units
  const [chosen, setChosen] = useState<number | null>(units[0]?.id ?? null)
  const unit = units.find((u) => u.id === chosen) ?? units[0]
  if (!unit) return null

  return (
    <section className="mb-8 space-y-3" aria-labelledby="unit-documents">
      <h2 id="unit-documents" className="text-lg font-semibold">
        Dokumente
      </h2>
      {property.multiUnit && units.length > 1 && (
        <div className="w-64 max-w-full space-y-1">
          <Label htmlFor="unit-documents-unit" className="text-xs text-muted-foreground">
            Einheit
          </Label>
          <Select value={String(unit.id)} onValueChange={(v) => setChosen(Number(v))}>
            <SelectTrigger id="unit-documents-unit" className="w-full">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              {units.map((u) => (
                <SelectItem key={u.id} value={String(u.id)}>
                  {u.name}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
        </div>
      )}
      <DocumentList
        key={unit.id}
        ownerType={UNIT_DOCUMENT_TYPE}
        ownerId={unit.id}
        canEdit={atLeast(unit.myRole, 'EDITOR')}
        categories={UNIT_DOCUMENT_CATEGORIES}
        idPrefix="unit-doc"
      />
    </section>
  )
}
