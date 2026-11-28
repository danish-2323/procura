import React from 'react';
import { createBrowserRouter, Navigate } from 'react-router-dom';
import { Layout } from './layout/Layout';
import { LoginPage } from '@/features/auth/LoginPage';
import { ProtectedRoute, RoleGuard } from '@/features/auth/ProtectedRoute';
import { UsersPage } from '@/features/admin/UsersPage';
import { DepartmentsPage } from '@/features/admin/DepartmentsPage';
import { ConfigPage } from '@/features/admin/ConfigPage';
import { RequisitionsPage } from '@/features/requisitions/RequisitionsPage';
import { RequisitionDetailPage } from '@/features/requisitions/RequisitionDetailPage';
import { ApprovalInboxPage } from '@/features/approvals/ApprovalInboxPage';
import { SuppliersPage } from '@/features/suppliers';
import { RfqListPage, RfqDetailPage } from '@/features/rfq';
import { SupplierPortalPage } from '@/features/supplier-portal';
import { PurchaseOrdersPage } from '@/features/purchase-orders';
import { ReceivingPage } from '@/features/receiving';
import { InventoryPage } from '@/features/inventory';
import { InvoicesPage } from '@/features/invoices';
import { AccountsPayablePage } from '@/features/accounts-payable';
import { InvoiceExtractionPage } from '@/features/invoice-extraction';

const PlaceholderPage: React.FC<{ title: string; phase: string }> = ({ title, phase }) => (
  <div className="bg-white rounded-xl border border-slate-200 p-8 shadow-sm">
    <div className="flex items-center justify-between mb-4">
      <h2 className="text-xl font-bold text-slate-800">{title}</h2>
      <span className="text-xs px-2.5 py-1 bg-blue-50 text-blue-700 font-semibold rounded-full border border-blue-200">
        Ships in {phase}
      </span>
    </div>
    <p className="text-slate-600 text-sm">
      Module authenticated with RBAC and department-scope isolation.
    </p>
  </div>
);

export const router = createBrowserRouter([
  {
    path: '/login',
    element: <LoginPage />,
  },
  {
    path: '/',
    element: <ProtectedRoute />,
    children: [
      {
        element: <Layout />,
        children: [
          { index: true, element: <Navigate to="/requisitions" replace /> },
          {
            path: 'requisitions',
            element: <RequisitionsPage />,
          },
          {
            path: 'requisitions/:id',
            element: <RequisitionDetailPage />,
          },
          {
            path: 'approvals',
            element: (
              <RoleGuard allowedRoles={['DEPARTMENT_MANAGER', 'FINANCE_MANAGER', 'DIRECTOR', 'SUPER_ADMIN']}>
                <ApprovalInboxPage />
              </RoleGuard>
            ),
          },
          {
            path: 'sourcing',
            element: (
              <RoleGuard allowedRoles={['SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'AUDITOR']}>
                <div className="space-y-6">
                  <div className="flex border-b border-slate-200 space-x-6 text-sm font-semibold text-slate-600">
                    <a href="#rfqs" className="pb-3 border-b-2 border-blue-600 text-blue-600">RFQs & Sourcing</a>
                    <a href="#suppliers" className="pb-3 text-slate-500 hover:text-slate-900">Supplier Directory</a>
                  </div>
                  <div id="rfqs">
                    <RfqListPage />
                  </div>
                  <div id="suppliers" className="pt-8 border-t border-slate-200">
                    <SuppliersPage />
                  </div>
                </div>
              </RoleGuard>
            ),
          },
          {
            path: 'sourcing/rfq/:id',
            element: (
              <RoleGuard allowedRoles={['SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'AUDITOR']}>
                <RfqDetailPage />
              </RoleGuard>
            ),
          },
          {
            path: 'supplier-portal',
            element: (
              <RoleGuard allowedRoles={['SUPPLIER']}>
                <SupplierPortalPage />
              </RoleGuard>
            ),
          },
          {
            path: 'orders',
            element: (
              <RoleGuard allowedRoles={['SUPER_ADMIN', 'PROCUREMENT_OFFICER', 'WAREHOUSE_MANAGER', 'FINANCE_MANAGER', 'AUDITOR']}>
                <PurchaseOrdersPage />
              </RoleGuard>
            ),
          },
          {
            path: 'invoices',
            element: (
              <RoleGuard allowedRoles={['SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR']}>
                <InvoicesPage />
              </RoleGuard>
            ),
          },
          {
            path: 'invoice-extraction',
            element: (
              <RoleGuard allowedRoles={['SUPER_ADMIN', 'FINANCE_MANAGER', 'FINANCE_DIRECTOR', 'CFO', 'PROCUREMENT_OFFICER', 'AUDITOR']}>
                <InvoiceExtractionPage />
              </RoleGuard>
            ),
          },
          {
            path: 'accounts-payable',
            element: (
              <RoleGuard allowedRoles={['SUPER_ADMIN', 'FINANCE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR']}>
                <AccountsPayablePage />
              </RoleGuard>
            ),
          },
          {
            path: 'receiving',
            element: (
              <RoleGuard allowedRoles={['SUPER_ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT_OFFICER', 'AUDITOR']}>
                <div className="space-y-6">
                  <div className="flex border-b border-slate-200 space-x-6 text-sm font-semibold text-slate-600">
                    <a href="#receiving" className="pb-3 border-b-2 border-blue-600 text-blue-600">Goods Receipt & Intake</a>
                    <a href="#inventory" className="pb-3 text-slate-500 hover:text-slate-900">Inventory & Quarantine Holds</a>
                  </div>
                  <div id="receiving">
                    <ReceivingPage />
                  </div>
                  <div id="inventory" className="pt-8 border-t border-slate-200">
                    <InventoryPage />
                  </div>
                </div>
              </RoleGuard>
            ),
          },
          {
            path: 'analytics/*',
            element: <PlaceholderPage title="Spend & Budget Analytics" phase="Phase 6" />,
          },
          {
            path: 'alerts/*',
            element: <PlaceholderPage title="Deterministic Anomaly Alerts" phase="Phase 6" />,
          },
          {
            path: 'audit/*',
            element: <PlaceholderPage title="Append-Only Audit Explorer" phase="Phase 6" />,
          },
          {
            path: 'admin',
            element: (
              <RoleGuard allowedRoles={['SUPER_ADMIN']}>
                <div className="space-y-6">
                  <div className="flex border-b border-slate-200 space-x-6 text-sm font-semibold text-slate-600">
                    <a href="#users" className="pb-3 border-b-2 border-blue-600 text-blue-600">Users</a>
                    <a href="#departments" className="pb-3 text-slate-500 hover:text-slate-900">Departments</a>
                    <a href="#config" className="pb-3 text-slate-500 hover:text-slate-900">System Config</a>
                  </div>
                  <div id="users">
                    <UsersPage />
                  </div>
                  <div id="departments" className="pt-8 border-t border-slate-200">
                    <DepartmentsPage />
                  </div>
                  <div id="config" className="pt-8 border-t border-slate-200">
                    <ConfigPage />
                  </div>
                </div>
              </RoleGuard>
            ),
          },
        ],
      },
    ],
  },
]);
