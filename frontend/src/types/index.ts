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

// Phase 4: Purchase Orders, Receiving & Inventory

export type PurchaseOrderStatus =
  | 'DRAFT'
  | 'CONFIRMED'
  | 'PARTIALLY_RECEIVED'
  | 'FULLY_RECEIVED'
  | 'CLOSED'
  | 'CANCELLED';

export interface PurchaseOrderItem {
  id: number;
  requisitionItemId?: number;
  name: string;
  quantity: number;
  unitPrice: number;
  taxRate: number;
  lineTotal: number;
}

export interface PurchaseOrder {
  id: number;
  poNumber: string;
  version: number;
  supplierId: number;
  supplierCompanyName: string;
  requisitionId: number;
  requisitionNumber: string;
  quotationId?: number;
  shipToWarehouseId: number;
  shipToWarehouseName: string;
  status: PurchaseOrderStatus;
  subtotal: number;
  taxTotal: number;
  grandTotal: number;
  currency: string;
  items: PurchaseOrderItem[];
  createdAt: string;
  updatedAt: string;
}

export interface GoodsReceiptItem {
  id: number;
  poItemId: number;
  poItemName: string;
  acceptedQty: number;
  damagedQty: number;
  missingQty: number;
  totalReceivedQty: number;
  remarks?: string;
}

export interface GoodsReceipt {
  id: number;
  receiptNumber: string;
  purchaseOrderId: number;
  poNumber: string;
  warehouseId: number;
  warehouseName: string;
  receivedById: number;
  receivedByName: string;
  receivedAt: string;
  items: GoodsReceiptItem[];
}

export type InventoryMovementType =
  | 'RECEIPT_ACCEPTED'
  | 'RECEIPT_QUARANTINE'
  | 'RELEASE_QUARANTINE'
  | 'RETURN_SUPPLIER'
  | 'ADJUSTMENT';

export interface InventoryItem {
  id: number;
  catalogItemId: number;
  itemName: string;
  itemDescription?: string;
  warehouseId?: number;
  warehouseCode?: string;
  warehouseName?: string;
  availableQty: number;
  quarantineQty: number;
  reorderLevel: number;
  updatedAt: string;
}

export interface InventoryMovement {
  id: number;
  inventoryId: number;
  itemName: string;
  movementType: InventoryMovementType;
  quantity: number;
  referenceType: string;
  referenceId: number;
  remarks?: string;
  createdAt: string;
}

// Phase 5: Invoices, 3-Way Matching & Accounts Payable

export type InvoiceStatus =
  | 'UPLOADED'
  | 'EXTRACTED'
  | 'MATCHING'
  | 'MATCHED'
  | 'DISCREPANCY'
  | 'APPROVED'
  | 'READY_FOR_PAYMENT';

export interface InvoiceItem {
  id: number;
  poItemId?: number;
  description: string;
  quantity: number;
  unitPrice: number;
  taxRate: number;
  lineTotal: number;
}

export interface InvoiceMatchDiscrepancy {
  id: number;
  invoiceId: number;
  invoiceItemId?: number;
  discrepancyType: string;
  expectedValue: string;
  actualValue: string;
  varianceAmount?: number;
  reason: string;
  isResolved: boolean;
  resolutionJustification?: string;
  resolvedById?: number;
  resolvedByName?: string;
  resolvedAt?: string;
  createdAt: string;
}

export interface Invoice {
  id: number;
  type: string;
  invoiceNumber: string;
  supplierId: number;
  supplierCompanyName: string;
  purchaseOrderId: number;
  poNumber: string;
  subtotal: number;
  tax: number;
  total: number;
  currency: string;
  status: InvoiceStatus;
  fileKey?: string;
  matchResultJson?: string;
  items: InvoiceItem[];
  discrepancies: InvoiceMatchDiscrepancy[];
  createdAt: string;
  updatedAt: string;
}


