import { ActionIcon, Button, Group, TextInput } from '@mantine/core'
import { IconPlus, IconTrash } from '@tabler/icons-react'
import type { Medication } from './types'

const FIELDS = [
  { key: 'name', label: 'Medicamento', example: 'Enalapril', flex: 2 },
  { key: 'dose', label: 'Dosis', example: '10 mg', flex: 1 },
  { key: 'schedule', label: 'Horario', example: '8 y 20 h', flex: 1 },
] as const

/** The list of medicines as rows that can be added and removed. */
export default function MedicationRows({ value, onChange }: { value: Medication[]; onChange: (rows: Medication[]) => void }) {
  return (
    <>
      {value.map((row, i) => (
        <Group key={i} gap="xs" wrap="nowrap" align="flex-end">
          {FIELDS.map(({ key, label, example, flex }) => (
            <TextInput key={key} label={i === 0 ? label : undefined} aria-label={label} placeholder={example} value={row[key]} style={{ flex }}
              onChange={(e) => onChange(value.map((r, j) => (j === i ? { ...r, [key]: e.currentTarget.value } : r)))} />
          ))}
          <ActionIcon variant="subtle" color="cardio" size="lg" aria-label="Quitar medicamento"
            onClick={() => onChange(value.filter((_, j) => j !== i))}><IconTrash size={16} /></ActionIcon>
        </Group>
      ))}
      <Button variant="subtle" size="xs" w="fit-content" leftSection={<IconPlus size={14} />}
        onClick={() => onChange([...value, { name: '', dose: '', schedule: '' }])}>Agregar medicamento</Button>
    </>
  )
}
