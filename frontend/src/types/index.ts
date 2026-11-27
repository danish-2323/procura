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
  departmentName?: string;
  warehouseId?: number;
  warehouseName?: string;
  status?: 'ACTIVE' | 'LOCKED' | 'SUSPENDED';
  isDeleted?: boolean;
  createdAt?: string;
}

export interface Department {
  id: number;
  name: string;
  budgetTotal: number;
  currency: string;
  fiscalYear: string;
  isDeleted: boolean;
  createdAt: string;
}

export interface SystemConfig {
  id: number;
  settingKey: string;
  settingValue: string;
  description: string;
  updatedAt: string;
}

export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export interface ApiError {
  timestamp: string;
  status: number;
  code: string;
  message: string;
  path: string;
  details?: Array<{
    field: string;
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

// Phase 3 Types
export type SupplierStatus = 'PENDING' | 'VERIFIED' | 'RESTRICTED' | 'REJECTED';
export type DocumentVerificationStatus = 'PENDING' | 'VERIFIED' | 'REJECTED' | 'EXPIRED';

export interface SupplierDocument {
  id: number;
  supplierId: number;
  type: string;
  storageKey: string;
  expiresOn: string;
  verificationStatus: DocumentVerificationStatus;
  verifiedBy?: number;
  verifiedAt?: string;
  createdAt: string;
}

export interface Supplier {
  id: number;
  companyName: string;
  email: string;
  taxId: string;
  verificationStatus: SupplierStatus;
  blacklisted: boolean;
  ratingAvg: number;
  createdAt: string;
  updatedAt: string;
  documents?: SupplierDocument[];
}

export type RfqStatus = 'DRAFT' | 'PUBLISHED' | 'CLOSED' | 'AWARDED' | 'CANCELLED';
export type QuotationStatus = 'SUBMITTED' | 'SHORTLISTED' | 'SELECTED' | 'REJECTED';

export interface RfqItem {
  id: number;
  rfqId: number;
  requisitionItemId: number;
  itemName: string;
  categoryName?: string;
  quantity: number;
}

export interface Rfq {
  id: number;
  rfqNumber: string;
  requisitionId: number;
  requisitionNumber: string;
  status: RfqStatus;
  deadline: string;
  version: number;
  createdAt: string;
  updatedAt: string;
  items: RfqItem[];
  invitedSupplierIds: number[];
  quotationsCount: number;
}

export interface QuotationItem {
  id: number;
  quotationId: number;
  rfqItemId: number;
  itemName: string;
  quantity: number;
  unitPrice: number;
  leadTimeDays: number;
  lineTotal: number;
}

export interface QuotationScore {
  id: number;
  quotationId: number;
  priceScore: number;
  deliveryScore: number;
  qualityScore: number;
  totalScore: number;
  explanation: string;
  createdAt: string;
}

export interface Quotation {
  id: number;
  rfqId: number;
  rfqNumber: string;
  supplierId: number;
  supplierName: string;
  status: QuotationStatus;
  totalAmount: number;
  currency: string;
  submittedAt: string;
  items: QuotationItem[];
  score?: QuotationScore;
}
