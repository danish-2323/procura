export type Role =
  | 'SUPER_ADMIN'
  | 'EMPLOYEE'
  | 'DEPARTMENT_MANAGER'
  | 'FINANCE_MANAGER'
  | 'PROCUREMENT_OFFICER'
  | 'WAREHOUSE_MANAGER'
  | 'DIRECTOR'
  | 'AUDITOR'
  | 'SUPPLIER';

export interface User {
  id: number;
  email: string;
  fullName: string;
  role: Role;
  departmentId?: number;
  warehouseId?: number;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  user: User;
}

export interface ApiError {
  timestamp: string;
  status: number;
  code: string;
  message: string;
  path: string;
  traceId?: string;
  ruleId?: string;
  fieldErrors?: Array<{
    field: string;
    rejectedValue?: string;
    message: string;
  }>;
}

export type RequisitionStatus =
  | 'DRAFT'
  | 'SUBMITTED'
  | 'PENDING_APPROVAL'
  | 'APPROVED'
  | 'REJECTED'
  | 'CANCELLED';

export interface Category {
  id: number;
  name: string;
  description: string;
}

export interface RequisitionItem {
  id?: number;
  categoryId: number;
  categoryName?: string;
  catalogItemId?: number;
  name: string;
  quantity: number;
  estimatedPrice: number;
  lineTotal?: number;
}

export interface ApprovalStep {
  id: number;
  requisitionId: number;
  sequence: number;
  approverRole: string;
  approverId?: number;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'SKIPPED' | 'ESCALATED' | 'DELEGATED';
  comment?: string;
  dueAt: string;
  decidedAt?: string;
}

export interface Requisition {
  id: number;
  requisitionNumber: string;
  requesterId: number;
  requesterName: string;
  requesterEmail: string;
  departmentId: number;
  departmentName: string;
  status: RequisitionStatus;
  totalAmount: number;
  currency: string;
  justification: string;
  neededBy: string;
  version: number;
  items: RequisitionItem[];
  approvalSteps: ApprovalStep[];
  createdAt: string;
  updatedAt: string;
}

export interface BudgetSummary {
  departmentId: number;
  departmentName: string;
  allocated: number;
  reserved: number;
  committed: number;
  spent: number;
  available: number;
  currency: string;
}
