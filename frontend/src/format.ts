import dayjs from 'dayjs'
import 'dayjs/locale/es'
import customParseFormat from 'dayjs/plugin/customParseFormat'
import relativeTime from 'dayjs/plugin/relativeTime'

dayjs.locale('es')
dayjs.extend(relativeTime)
dayjs.extend(customParseFormat)

const pesos = (digits: number) => new Intl.NumberFormat('es-AR', { style: 'currency', currency: 'ARS', minimumFractionDigits: digits, maximumFractionDigits: digits })
const whole = pesos(0)
const withCents = pesos(2)

export const money = (value: string | number | null | undefined) => {
  const amount = Number(value ?? 0)
  return (Number.isInteger(amount) ? whole : withCents).format(amount)
}
export const fdate = (value: string | null | undefined) => (value ? dayjs(value).format('DD/MM/YYYY') : '—')
export const fdatetime = (value: string | null | undefined) => (value ? dayjs(value).format('DD/MM/YYYY HH:mm') : '—')
export const ftime = (value: string) => dayjs(value).format('HH:mm')
export const fago = (value: string) => dayjs(value).fromNow()
export const fmonth = (value: string) => {
  const text = dayjs(value.length === 7 ? `${value}-01` : value).format('MMMM YYYY')
  return text.charAt(0).toUpperCase() + text.slice(1)
}
export const isoDay = (d: Date | dayjs.Dayjs | string) => dayjs(d).format('YYYY-MM-DD')
export const today = () => isoDay(dayjs())

/** A date typed by hand: day, month and year, with or without zeros. By default 05/06/1940 was read as the 6th of May. */
export const typedDate = (text: string) => {
  const date = dayjs(text.trim().replace(/[-.]/g, '/'), ['DD/MM/YYYY', 'D/M/YYYY'], true)
  return date.isValid() ? isoDay(date) : null
}

/** Without accents or capitals, to search: "losartan" finds "Losartán". */
export const plain = (text: string) => text.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

export const RESIDENT_STATUS: Record<string, { label: string; color: string }> = {
  ACTIVE: { label: 'Alojado', color: 'eucalyptus' },
  PENDING_REVIEW: { label: 'Falta confirmar', color: 'marigold' },
  DISCHARGED: { label: 'Egresado', color: 'slate' },
}

export const FIELD_LABEL: Record<string, string> = {
  bloodType: 'Grupo sanguíneo',
  diagnoses: 'Diagnósticos',
  allergies: 'Alergias',
  mobility: 'Movilidad',
  clinicalSummary: 'Resumen clínico',
  observations: 'Observaciones',
  medications: 'Medicación',
}

export const NOTE_KIND: Record<string, { label: string; color: string }> = {
  CONTROL: { label: 'Control', color: 'eucalyptus' },
  TREATMENT: { label: 'Tratamiento', color: 'blue' },
  MEDICATION: { label: 'Medicación', color: 'grape' },
  INCIDENT: { label: 'Incidente', color: 'cardio' },
}

export const MEAL_LABEL: Record<string, string> = {
  BREAKFAST: 'Desayuno', LUNCH: 'Almuerzo', SNACK: 'Merienda', DINNER: 'Cena',
}
export const MEALS = ['BREAKFAST', 'LUNCH', 'SNACK', 'DINNER'] as const

export const KIND_LABEL: Record<string, string> = { MEDICATION: 'Medicamentos', FOOD: 'Alimentos' }

export const ORDER_STATUS: Record<string, { label: string; color: string }> = {
  REQUESTED: { label: 'Pedido', color: 'blue' },
  PENDING_APPROVAL: { label: 'Para aprobar', color: 'marigold' },
  APPROVED: { label: 'Aprobado', color: 'eucalyptus' },
  REJECTED: { label: 'Rechazado', color: 'cardio' },
  SENT: { label: 'Enviado al proveedor', color: 'cyan' },
  RECEIVED: { label: 'Recibido', color: 'slate' },
}

export const MOVEMENT_LABEL: Record<string, string> = {
  CONSUMPTION: 'Uso', RECEIVED: 'Ingreso por pedido', ADJUSTMENT: 'Ajuste', NEW_ITEM: 'Alta del artículo',
}

export const METHOD_LABEL: Record<string, string> = {
  CASH: 'Efectivo', TRANSFER: 'Transferencia', DEBIT: 'Débito', CREDIT: 'Crédito',
}

export const APPOINTMENT_STATUS: Record<string, { label: string; color: string }> = {
  SCHEDULED: { label: 'Programado', color: 'blue' },
  DONE: { label: 'Realizado', color: 'eucalyptus' },
  CANCELLED: { label: 'Cancelado', color: 'slate' },
}

export const ACTION_LABEL: Record<string, string> = {
  login: 'Inicio de sesión', create: 'Alta', update: 'Modificación', admit: 'Ingreso de residente',
  confirm: 'Confirmación de ingreso', discharge: 'Egreso', change_request: 'Pedido de cambio clínico',
  approve: 'Aprobación', reject: 'Rechazo', revert: 'Restauración de versión', consume: 'Uso de inventario',
  request: 'Pedido de compra', process: 'Pedido completado', send: 'Envío al proveedor', receive: 'Recepción',
  pay: 'Cobro', export: 'Descarga de informe', assign_diet: 'Cambio de alimentación',
  assign_nurse: 'Asignación de enfermero/a', unassign_nurse: 'Quita de enfermero/a', close: 'Cierre de turno',
  enroll: 'Inscripción', unenroll: 'Baja de inscripción', save: 'Carga de menú',
  password_change: 'Cambio de contraseña', password_reset: 'Blanqueo de contraseña',
  '2fa_enable': 'Activó el segundo factor', '2fa_disable': 'Desactivó el segundo factor',
}

export const ENTITY_LABEL: Record<string, string> = {
  user: 'Usuario', resident: 'Residente', medical_record: 'Ficha médica', change_request: 'Pedido de cambio',
  inventory_item: 'Inventario', purchase_order: 'Pedido de compra', fee_invoice: 'Cuota', appointment: 'Turno',
  activity: 'Actividad', report: 'Informe', waitlist: 'Lista de espera', diet: 'Alimentación', menu: 'Menú',
  supplier: 'Proveedor', physician: 'Médico', care_note: 'Registro de cuidado',
}

export const initials = (name: string) =>
  name.replace(/^(Dr\.|Dra\.|Lic\.)\s*/, '').split(/[\s,]+/).filter(Boolean).slice(0, 2).map((p) => p[0]).join('').toUpperCase()
