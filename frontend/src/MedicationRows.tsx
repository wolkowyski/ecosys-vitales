import { ActionIcon, Button, TextInput } from '@mantine/core'
import { IconPlus, IconTrash } from '@tabler/icons-react'
import type { Medication } from './types'

const FIELDS = [
  { key: 'name', label: 'Medicamento', example: 'Enalapril' },
  { key: 'dose', label: 'Dosis', example: '10 mg' },
  { key: 'schedule', label: 'Horario', example: '8 y 20 h' },
] as const

/** The list of medicines as rows that can be added and removed. */
export default function MedicationRows({ value, onChange }: { value: Medication[]; onChange: (rows: Medication[]) => void }) {
  return (
    <>
      {value.map((row, i) => (
        <div key={i} className="medication-row">
          {FIELDS.map(({ key, label, example }) => (
            <TextInput key={key} label={i === 0 ? label : undefined} aria-label={label} placeholder={example} value={row[key]}
              onChange={(e) => onChange(value.map((r, j) => (j === i ? { ...r, [key]: e.currentTarget.value } : r)))} />
          ))}
          <ActionIcon variant="subtle" color="cardio" size="lg" aria-label="Quitar medicamento"
            onClick={() => onChange(value.filter((_, j) => j !== i))}><IconTrash size={16} /></ActionIcon>
        </div>
      ))}
      <Button variant="subtle" size="xs" w="fit-content" leftSection={<IconPlus size={14} />}
        onClick={() => onChange([...value, { name: '', dose: '', schedule: '' }])}>Agregar medicamento</Button>
    </>
  )
}
