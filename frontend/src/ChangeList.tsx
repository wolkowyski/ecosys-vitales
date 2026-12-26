import { Table } from '@mantine/core'
import { FIELD_LABEL } from './format'
import type { FieldChange, Medication } from './types'

function show(value: unknown): string {
  if (value === null || value === undefined || value === '') return '(vacío)'
  if (Array.isArray(value)) {
    return (value as Medication[]).map((m) => `${m.name} ${m.dose} (${m.schedule})`).join('; ') || '(ninguna)'
  }
  return String(value)
}

/** Before/after of each field of a clinical change. */
export default function ChangeList({ changes }: { changes: FieldChange[] }) {
  return (
    <Table fz="sm" withRowBorders={false} verticalSpacing={3}>
      <Table.Tbody>
        {changes.map((c) => (
          <Table.Tr key={c.field}>
            <Table.Td w={150} c="slate.7" valign="top">{FIELD_LABEL[c.field] ?? c.field}</Table.Td>
            <Table.Td>
              <div className="diff-before">{show(c.before)}</div>
              <div className="diff-after">{show(c.after)}</div>
            </Table.Td>
          </Table.Tr>
        ))}
      </Table.Tbody>
    </Table>
  )
}
