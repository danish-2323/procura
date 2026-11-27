import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { apiClient } from '@/lib/api';
import { useAuth } from '@/features/auth/AuthContext';
import { Requisition, RequisitionStatus, BudgetSummary } from '@/types';
import { RequisitionFormModal } from './RequisitionFormModal';
import { Plus, Copy, Eye, Clock, CheckCircle2, XCircle, AlertCircle } from 'lucide-react';

export const RequisitionsPage: React.FC = () => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [isModalOpen, setIsModalOpen] = useState(false);

  // Fetch requisitions
  const { data: requisitionsData, isLoading } = useQuery({
    queryKey: ['requisitions'],
    queryFn: () => apiClient<{ data: { content: Requisition[] } }>('/requisitions?size=100'),
  });
  const requisitions = requisitionsData?.data?.content || [];

  // Fetch department budget
  const deptId = user?.departmentId || 1;
  const { data: budgetData } = useQuery({
    queryKey: ['budget', deptId],
    queryFn: () => apiClient<{ data: BudgetSummary }>(`/departments/${deptId}/budget/summary`),
  });
  const budget = budgetData?.data;

  // Clone mutation
  const cloneMutation = useMutation({
    mutationFn: (id: number) => apiClient(`/requisitions/${id}/clone`, { method: 'POST' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['requisitions'] });
    },
  });

  const filteredRequisitions = requisitions.filter(r => {
    if (statusFilter === 'ALL') return true;
    return r.status === statusFilter;
  });

  const getStatusBadge = (status: RequisitionStatus) => {
    switch (status) {
      case 'DRAFT':
        return <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700"><Clock className="h-3 w-3" /> Draft</span>;
      case 'PENDING_APPROVAL':
        return <span className="inline-flex items-center gap-1 rounded-full bg-amber-100 px-2.5 py-0.5 text-xs font-medium text-amber-800"><AlertCircle className="h-3 w-3" /> Pending Approval</span>;
      case 'APPROVED':
        return <span className="inline-flex items-center gap-1 rounded-full bg-emerald-100 px-2.5 py-0.5 text-xs font-medium text-emerald-800"><CheckCircle2 className="h-3 w-3" /> Approved</span>;
      case 'REJECTED':
        return <span className="inline-flex items-center gap-1 rounded-full bg-rose-100 px-2.5 py-0.5 text-xs font-medium text-rose-800"><XCircle className="h-3 w-3" /> Rejected</span>;
      case 'CANCELLED':
        return <span className="inline-flex items-center gap-1 rounded-full bg-zinc-100 px-2.5 py-0.5 text-xs font-medium text-zinc-600">Cancelled</span>;
      default:
        return <span className="inline-flex items-center rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-600">{status}</span>;
    }
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Purchase Requisitions</h1>
          <p className="text-sm text-slate-500">
            Create, track, and manage departmental purchase requests with automated approval routing.
          </p>
        </div>
        <button
          onClick={() => setIsModalOpen(true)}
          className="inline-flex items-center gap-2 rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-blue-700"
        >
          <Plus className="h-4 w-4" /> New Requisition
        </button>
      </div>

      {/* Department Budget Widget */}
      {budget && (
        <div className="grid grid-cols-2 md:grid-cols-4 gap-4 rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div>
            <p className="text-xs font-medium text-slate-400">Total Department Budget</p>
            <p className="text-xl font-bold text-slate-900 mt-1">
              ₹{Number(budget.allocated).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
            </p>
            <span className="text-xs text-slate-400">{budget.departmentName}</span>
          </div>
          <div>
            <p className="text-xs font-medium text-slate-400">Reserved (Approved Reqs)</p>
            <p className="text-xl font-bold text-amber-600 mt-1">
              ₹{Number(budget.reserved).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
            </p>
            <span className="text-xs text-slate-400">Funds reserved for POs</span>
          </div>
          <div>
            <p className="text-xs font-medium text-slate-400">Committed & Spent</p>
            <p className="text-xl font-bold text-blue-600 mt-1">
              ₹{(Number(budget.committed) + Number(budget.spent)).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
            </p>
            <span className="text-xs text-slate-400">POs & Invoices</span>
          </div>
          <div>
            <p className="text-xs font-medium text-slate-400">Remaining Available</p>
            <p className="text-xl font-bold text-emerald-600 mt-1">
              ₹{Number(budget.available).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
            </p>
            <span className="text-xs text-slate-400">Available to request</span>
          </div>
        </div>
      )}

      {/* Filter Tabs */}
      <div className="flex items-center gap-2 border-b border-slate-200 pb-2 overflow-x-auto text-sm">
        {['ALL', 'DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'CANCELLED'].map(tab => (
          <button
            key={tab}
            onClick={() => setStatusFilter(tab)}
            className={`rounded-lg px-3 py-1.5 font-medium transition-colors ${
              statusFilter === tab
                ? 'bg-blue-50 text-blue-700'
                : 'text-slate-600 hover:bg-slate-100'
            }`}
          >
            {tab.replace('_', ' ')}
          </button>
        ))}
      </div>

      {/* Table */}
      <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm text-slate-600">
            <thead className="border-b border-slate-200 bg-slate-50 text-xs font-semibold uppercase text-slate-500">
              <tr>
                <th className="px-6 py-3.5">Requisition #</th>
                <th className="px-6 py-3.5">Requester</th>
                <th className="px-6 py-3.5">Department</th>
                <th className="px-6 py-3.5">Justification</th>
                <th className="px-6 py-3.5 text-right">Total Amount</th>
                <th className="px-6 py-3.5 text-center">Status</th>
                <th className="px-6 py-3.5 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {isLoading ? (
                <tr>
                  <td colSpan={7} className="px-6 py-8 text-center text-slate-400">
                    Loading requisitions...
                  </td>
                </tr>
              ) : filteredRequisitions.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-6 py-8 text-center text-slate-400">
                    No requisitions found matching the selected filter.
                  </td>
                </tr>
              ) : (
                filteredRequisitions.map(req => (
                  <tr key={req.id} className="hover:bg-slate-50/80 transition-colors">
                    <td className="px-6 py-4 font-semibold text-slate-900">
                      <Link to={`/requisitions/${req.id}`} className="text-blue-600 hover:underline">
                        {req.requisitionNumber}
                      </Link>
                    </td>
                    <td className="px-6 py-4">
                      <div>
                        <p className="font-medium text-slate-900">{req.requesterName}</p>
                        <p className="text-xs text-slate-400">{req.requesterEmail}</p>
                      </div>
                    </td>
                    <td className="px-6 py-4">{req.departmentName}</td>
                    <td className="px-6 py-4 max-w-xs truncate text-slate-700" title={req.justification}>
                      {req.justification}
                    </td>
                    <td className="px-6 py-4 text-right font-semibold text-slate-900">
                      ₹{Number(req.totalAmount).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
                    </td>
                    <td className="px-6 py-4 text-center">
                      {getStatusBadge(req.status)}
                    </td>
                    <td className="px-6 py-4 text-right">
                      <div className="flex items-center justify-end gap-2">
                        <Link
                          to={`/requisitions/${req.id}`}
                          className="inline-flex items-center gap-1 rounded-md border border-slate-200 px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
                        >
                          <Eye className="h-3.5 w-3.5" /> View
                        </Link>
                        {(req.status === 'REJECTED' || req.status === 'CANCELLED') && (
                          <button
                            onClick={() => cloneMutation.mutate(req.id)}
                            disabled={cloneMutation.isPending}
                            title="Clone into a new draft"
                            className="inline-flex items-center gap-1 rounded-md border border-slate-200 px-2.5 py-1 text-xs font-medium text-blue-600 hover:bg-blue-50"
                          >
                            <Copy className="h-3.5 w-3.5" /> Clone
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      <RequisitionFormModal
        isOpen={isModalOpen}
        onClose={() => setIsModalOpen(false)}
        onSuccess={() => setIsModalOpen(false)}
      />
    </div>
  );
};
