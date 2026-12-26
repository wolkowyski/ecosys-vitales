export type Role = 'MANAGER' | 'HEAD_NURSE' | 'NURSE' | 'HEAD_COOK' | 'COOK' | 'RECEPTIONIST' | 'ADMINISTRATIVE'

export interface Me {
  id: number
  username: string
  fullName: string
  email: string | null
  role: Role
  roleLabel: string
  area: string
  permissions: string[]
  chatChannels: string[]
  mustChangePassword: boolean
  totpEnabled: boolean
}

export interface Notification {
  id: number
  createdAt: string
  kind: string
  title: string
  body: string | null
  link: string | null
  read: boolean
}

export type ResidentStatus = 'ACTIVE' | 'PENDING_REVIEW' | 'DISCHARGED'

export interface ResidentRow {
  id: number
  firstName: string
  lastName: string
  dni: string
  age: number
  room: string
  physician: string | null
  status: ResidentStatus
  admittedOn: string
  diet: string | null
  specialDiet: boolean
  nurses: string[]
}

export interface NurseOut { id: number; name: string; role: string; residents: number }

export interface Resident {
  id: number
  firstName: string
  lastName: string
  dni: string
  birthDate: string
  age: number
  phone: string | null
  address: string | null
  emergencyContact: string
  emergencyPhone: string
  roomId: number | null
  room: string | null
  physicianId: number | null
  physician: string | null
  physicianPhone: string | null
  admittedOn: string
  status: ResidentStatus
  monthlyFee: number
  confirmedBy: string | null
  confirmedAt: string | null
  dischargedOn: string | null
  dischargeReason: string | null
  diet: string | null
  dietObjective: string | null
  nurses: NurseOut[]
}

export interface Room { id: number; number: string; floor: number; beds: number; free: number; occupants: string[] }
export interface Physician { id: number; fullName: string; specialty: string | null; phone: string | null }
export interface WaitlistEntry {
  id: number
  fullName: string
  contact: string | null
  notes: string | null
  createdAt: string
  notifiedAt: string | null
}

export interface Medication { name: string; dose: string; schedule: string }
export interface ClinicalData {
  bloodType: string | null
  diagnoses: string | null
  allergies: string | null
  mobility: string | null
  clinicalSummary: string | null
  observations: string | null
  medications: Medication[]
}
export interface FieldChange { field: string; before: unknown; after: unknown }
export interface ChangeRequest {
  id: number
  residentId: number
  residentName: string
  baseVersion: number
  reason: string
  status: 'PENDING' | 'APPROVED' | 'REJECTED'
  requestedBy: string
  requestedAt: string
  decidedBy: string | null
  decidedAt: string | null
  decisionNote: string | null
  changes: FieldChange[]
}
export interface MedicalRecord {
  residentId: number
  version: number
  data: ClinicalData
  updatedAt: string
  updatedBy: string | null
  pendingRequests: ChangeRequest[]
}
export interface RecordVersion {
  version: number
  changedAt: string
  changedBy: string
  reason: string
  changedFields: string[]
}
export interface Applied {
  version: number
  pendingRequestId: number | null
  appliedFields: string[]
  pendingFields: string[]
}
export type NoteKind = 'CONTROL' | 'TREATMENT' | 'MEDICATION' | 'INCIDENT'
export interface CareNote {
  id: number
  at: string
  kind: NoteKind
  description: string
  systolic: number | null
  diastolic: number | null
  heartRate: number | null
  temperature: number | null
  author: string
}

export interface Diet {
  id: number
  name: string
  description: string | null
  restrictions: string | null
  dailyCalories: number | null
  special: boolean
  residents: number
}
export interface DietHistory {
  id: number
  diet: string
  startDate: string
  endDate: string | null
  objective: string | null
  assignedBy: string
}
export type Meal = 'BREAKFAST' | 'LUNCH' | 'SNACK' | 'DINNER'
export interface MenuOut { id: number; dietId: number; diet: string; day: string; meal: Meal; dishes: string; notes: string | null }
export interface KitchenRow {
  residentId: number
  resident: string
  room: string
  dietId: number
  diet: string
  restrictions: string | null
  special: boolean
  objective: string | null
}
export interface KitchenBoard { day: string; residents: KitchenRow[]; menus: MenuOut[]; dietsWithoutMenu: string[] }

export type Kind = 'MEDICATION' | 'FOOD'
export interface Item {
  id: number
  kind: Kind
  name: string
  unit: string
  quantity: number
  minQuantity: number
  expiresOn: string | null
  details: string | null
  low: boolean
  expiring: boolean
}
export interface Movement {
  id: number
  at: string
  item: string
  quantity: number
  reason: string
  resident: string | null
  user: string
  notes: string | null
}
export interface Supplier { id: number; name: string; kind: Kind; phone: string | null; email: string | null; address: string | null }
export type OrderStatus = 'REQUESTED' | 'PENDING_APPROVAL' | 'APPROVED' | 'REJECTED' | 'SENT' | 'RECEIVED'
export interface OrderLine {
  id: number
  itemId: number
  item: string
  unit: string
  quantity: number
  unitPrice: number | null
  obtained: boolean | null
  stock: number
}
export interface Order {
  id: number
  kind: Kind
  priority: 'LOW' | 'URGENT'
  status: OrderStatus
  supplier: string | null
  notes: string | null
  requestedBy: string
  requestedAt: string
  decidedBy: string | null
  decidedAt: string | null
  decisionNote: string | null
  receivedAt: string | null
  total: number
  lines: OrderLine[]
}

export interface Appointment {
  id: number
  residentId: number
  resident: string
  room: string
  physician: string | null
  startsAt: string
  reason: string
  status: 'SCHEDULED' | 'DONE' | 'CANCELLED'
  notes: string | null
  createdBy: string
}
export interface Activity {
  id: number
  title: string
  description: string | null
  startsAt: string
  place: string
  capacity: number
  enrolled: number
  residents: { id: number; name: string }[]
}

export interface Invoice {
  id: number
  residentId: number
  resident: string
  room: string
  period: string
  amount: number
  status: 'PENDING' | 'PAID'
  paidAt: string | null
  method: string | null
  receivedBy: string | null
}
export interface Finance {
  from: string
  income: number
  expenses: number
  balance: number
  pendingFees: number
  pendingInvoices: number
  months: { month: string; income: number; expenses: number }[]
}

export interface Channel { channel: string; label: string; unread: number; lastMessage: string | null; lastAt: string | null }
export interface ChatMessage { id: number; channel: string; author: string; mine: boolean; body: string; sentAt: string }

export interface Summary {
  from: string
  to: string
  kpis: {
    beds: number
    occupiedBeds: number
    activeResidents: number
    pendingReview: number
    admissions: number
    discharges: number
    feesCollected: number
    feesPending: number
    careNotes: number
    ordersReceived: number
  }
  admissionsByMonth: { month: string; admissions: number; discharges: number }[]
  medicationUse: { item: string; units: number; unit: string }[]
  staffActivity: { name: string; role: string; careNotes: number; medicationGiven: number }[]
  ageGroups: { group: string; residents: number }[]
}

export interface UserOut {
  id: number
  username: string
  fullName: string
  email: string | null
  role: Role
  roleLabel: string
  area: string
  active: boolean
  mustChangePassword: boolean
  totpEnabled: boolean
  createdAt: string
}
export interface RoleOut { role: Role; label: string; area: string; permissions: string[] }
export interface AuditEntry {
  id: number
  at: string
  user: string | null
  action: string
  entity: string
  entityId: number | null
  detail: string | null
}
