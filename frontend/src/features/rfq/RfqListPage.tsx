import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { apiClient } from '@/lib/api';
import { Rfq, PagedResponse, RfqStatus, Requisition, Supplier } from '@/types';
import { 
  FileSpreadsheet, 
  Search, 
  Plus, 
  Clock, 
  Users, 
  ArrowRight
} from 'lucide-react';

export const RfqListPage: React.FC = () => {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [searchTerm, setSearchTerm] = useState('');
  const [showCreateModal, setShowCreateModal] = useState(false);

  // Create RFQ form states
  const [selectedReqId, setSelectedReqId] = useState<number | ''>('');
  const [deadlineStr, setDeadlineStr] = useState('');
  const [selectedSuppliers, setSelectedSuppliers] = useState<number[]>([]);

  // 1. Fetch RFQs
  const { data: pagedData, isLoading } = useQuery<PagedResponse<Rfq>>({
    queryKey: ['rfqs', statusFilter, searchTerm],
    queryFn: async () => {
      const params = new URLSearchParams();
      if (statusFilter !== 'ALL') params.append('status', statusFilter);
      if (searchTerm) params.append('search', searchTerm);
      const res = await apiClient<{ data: PagedResponse<Rfq> }>(`/rfqs?${params.toString()}`);
      return res.data;
    },
  });

  // 2. Fetch Approved Requisitions for RFQ creation (BR-03)
  const { data: approvedReqs } = useQuery<PagedResponse<Requisition>>({
    queryKey: ['requisitions-approved'],
    queryFn: async () => {
      const res = await apiClient<{ data: PagedResponse<Requisition> }>('/requisitions?status=APPROVED');
      return res.data;
    },
    enabled: showCreateModal,
  });

  // 3. Fetch Eligible Verified Suppliers (BR-09)
  const { data: eligibleSuppliers } = useQuery<Supplier[]>({
    queryKey: ['eligible-suppliers'],
    queryFn: async () => {
      const res = await apiClient<{ data: Supplier[] }>('/suppliers/eligible');
      return res.data;
    },
    enabled: showCreateModal,
  });

  const createRfqMutation = useMutation({
    mutationFn: async (payload: { requisitionId: number; deadline: string; initialSupplierIds: number[] }) => {
      return apiClient('/rfqs', {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['rfqs'] });
      setShowCreateModal(false);
      setSelectedReqId('');
      setDeadlineStr('');
      setSelectedSuppliers([]);
    },
  });

  const publishMutation = useMutation({
    mutationFn: async (id: number) => {
      return apiClient(`/rfqs/${id}/publish`, { method: 'POST' });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['rfqs'] });
    },
  });

  const getStatusBadge = (status: RfqStatus) => {
    switch (status) {
      case 'PUBLISHED':
        return <span className="px-2 py-0.5 rounded text-xs font-semibold bg-emerald-100 text-emerald-800">Published</span>;
      case 'CLOSED':
        return <span className="px-2 py-0.5 rounded text-xs font-semibold bg-amber-100 text-amber-800">Closed (Evaluating)</span>;
      case 'AWARDED':
        return <span className="px-2 py-0.5 rounded text-xs font-semibold bg-blue-100 text-blue-800">Awarded</span>;
      case 'CANCELLED':
        return <span className="px-2 py-0.5 rounded text-xs font-semibold bg-rose-100 text-rose-800">Cancelled</span>;
      default:
        return <span className="px-2 py-0.5 rounded text-xs font-semibold bg-slate-100 text-slate-800">Draft</span>;
    }
  };

  const toggleSupplier = (supId: number) => {
    setSelectedSuppliers((prev) =>
      prev.includes(supId) ? prev.filter((id) => id !== supId) : [...prev, supId]
    );
  };

  return (
    <div className="space-y-6">
      {/* Top Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight flex items-center gap-2">
            <FileSpreadsheet className="w-6 h-6 text-blue-600" />
            Sourcing & RFQ Management
          </h1>
          <p className="text-xs text-slate-500 mt-1">
            Initiate RFQs from approved requisitions (BR-03), invite verified vendors (BR-09), and track incoming quotations.
          </p>
        </div>
        <button
          onClick={() => setShowCreateModal(true)}
          className="inline-flex items-center gap-1.5 px-3 py-2 bg-blue-600 hover:bg-blue-700 text-white text-xs font-semibold rounded-lg shadow-sm transition"
        >
          <Plus className="w-4 h-4" />
          Create RFQ
        </button>
      </div>

      {/* Filter and Search Bar */}
      <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-2 flex-1 min-w-[260px]">
          <Search className="w-4 h-4 text-slate-400" />
          <input
            type="text"
            placeholder="Search RFQs by number or requisition..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="w-full text-xs text-slate-800 focus:outline-none bg-transparent"
          />
        </div>

        <div className="flex items-center gap-2">
          <span className="text-xs font-semibold text-slate-500">Status:</span>
          {['ALL', 'DRAFT', 'PUBLISHED', 'CLOSED', 'AWARDED', 'CANCELLED'].map((st) => (
            <button
              key={st}
              onClick={() => setStatusFilter(st)}
              className={`px-2.5 py-1 text-xs rounded-md font-medium transition ${
                statusFilter === st
                  ? 'bg-slate-900 text-white'
                  : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
              }`}
            >
              {st}
            </button>
          ))}
        </div>
      </div>

      {/* Main Table */}
      <div className="bg-white rounded-xl border border-slate-200 shadow-sm overflow-hidden">
        <table className="w-full text-left text-xs text-slate-600">
          <thead className="bg-slate-50 border-b border-slate-200 text-slate-700 font-semibold uppercase tracking-wider">
            <tr>
              <th className="px-4 py-3">RFQ Number</th>
              <th className="px-4 py-3">Linked Requisition</th>
              <th className="px-4 py-3">Deadline (UTC)</th>
              <th className="px-4 py-3">Invited Vendors</th>
              <th className="px-4 py-3">Quotes</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 font-medium">
            {isLoading ? (
              <tr>
                <td colSpan={7} className="text-center py-8 text-slate-400">Loading RFQs...</td>
              </tr>
            ) : pagedData?.content?.length === 0 ? (
              <tr>
                <td colSpan={7} className="text-center py-8 text-slate-400">No RFQs found.</td>
              </tr>
            ) : (
              pagedData?.content?.map((rfq) => (
                <tr key={rfq.id} className="hover:bg-slate-50/80 transition">
                  <td className="px-4 py-3 font-semibold text-blue-600">
                    <button
                      onClick={() => navigate(`/sourcing/rfq/${rfq.id}`)}
                      className="hover:underline flex items-center gap-1 font-mono"
                    >
                      {rfq.rfqNumber}
                    </button>
                  </td>
                  <td className="px-4 py-3 font-mono text-slate-700">{rfq.requisitionNumber}</td>
                  <td className="px-4 py-3 text-slate-600">
                    <span className="flex items-center gap-1">
                      <Clock className="w-3.5 h-3.5 text-slate-400" />
                      {new Date(rfq.deadline).toLocaleString()}
                    </span>
                  </td>
                  <td className="px-4 py-3">
                    <span className="inline-flex items-center gap-1 text-slate-700 font-semibold">
                      <Users className="w-3.5 h-3.5 text-slate-400" />
                      {rfq.invitedSupplierIds?.length || 0}
                    </span>
                  </td>
                  <td className="px-4 py-3 font-semibold text-slate-900">{rfq.quotationsCount}</td>
                  <td className="px-4 py-3">{getStatusBadge(rfq.status)}</td>
                  <td className="px-4 py-3 text-right space-x-2">
                    {rfq.status === 'DRAFT' && (
                      <button
                        onClick={() => publishMutation.mutate(rfq.id)}
                        disabled={publishMutation.isPending || !rfq.invitedSupplierIds?.length}
                        className="px-2.5 py-1 text-xs font-semibold bg-emerald-600 hover:bg-emerald-700 text-white rounded-md transition disabled:opacity-40"
                      >
                        Publish RFQ
                      </button>
                    )}
                    <button
                      onClick={() => navigate(`/sourcing/rfq/${rfq.id}`)}
                      className="px-2.5 py-1 text-xs font-semibold bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-md transition inline-flex items-center gap-1"
                    >
                      Details & Evaluation
                      <ArrowRight className="w-3 h-3" />
                    </button>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {/* Create RFQ Modal */}
      {showCreateModal && (
        <div className="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl border border-slate-200 max-w-xl w-full p-6 shadow-xl space-y-4 max-h-[90vh] overflow-y-auto">
            <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
              <Plus className="w-5 h-5 text-blue-600" />
              Create Request for Quotation (RFQ)
            </h2>
            <div className="space-y-4 text-xs">
              {/* Select Approved Requisition (BR-03) */}
              <div>
                <label className="font-semibold text-slate-700 block mb-1">
                  Approved Requisition (BR-03 Enforced)
                </label>
                <select
                  value={selectedReqId}
                  onChange={(e) => setSelectedReqId(Number(e.target.value) || '')}
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 focus:outline-none focus:border-blue-600"
                >
                  <option value="">-- Select an Approved Requisition --</option>
                  {approvedReqs?.content?.map((req) => (
                    <option key={req.id} value={req.id}>
                      {req.requisitionNumber} - {req.justification} (₹{req.totalAmount.toLocaleString()})
                    </option>
                  ))}
                </select>
              </div>

              {/* Deadline */}
              <div>
                <label className="font-semibold text-slate-700 block mb-1">
                  Submission Deadline (UTC)
                </label>
                <input
                  type="datetime-local"
                  value={deadlineStr}
                  onChange={(e) => setDeadlineStr(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 focus:outline-none focus:border-blue-600"
                />
              </div>

              {/* Select Eligible Verified Suppliers (BR-09) */}
              <div>
                <label className="font-semibold text-slate-700 block mb-1 flex items-center justify-between">
                  <span>Invite Suppliers (Only VERIFIED non-blacklisted - BR-09)</span>
                  <span className="text-[11px] text-blue-600">{selectedSuppliers.length} selected</span>
                </label>
                <div className="max-h-48 overflow-y-auto border border-slate-200 rounded-lg p-2 space-y-1.5 bg-slate-50/50">
                  {eligibleSuppliers?.length === 0 ? (
                    <div className="text-center py-4 text-slate-400">No verified suppliers available.</div>
                  ) : (
                    eligibleSuppliers?.map((sup) => (
                      <label
                        key={sup.id}
                        className="flex items-center gap-2.5 p-2 rounded-md hover:bg-white cursor-pointer transition border border-transparent hover:border-slate-200"
                      >
                        <input
                          type="checkbox"
                          checked={selectedSuppliers.includes(sup.id)}
                          onChange={() => toggleSupplier(sup.id)}
                          className="rounded text-blue-600"
                        />
                        <div className="flex-1">
                          <span className="font-semibold text-slate-900">{sup.companyName}</span>
                          <span className="text-slate-500 font-mono text-[11px] ml-2">Tax ID: {sup.taxId}</span>
                        </div>
                        <span className="text-amber-600 font-semibold text-[11px]">★ {sup.ratingAvg.toFixed(1)}</span>
                      </label>
                    ))
                  )}
                </div>
              </div>
            </div>

            <div className="flex items-center justify-end gap-2 pt-3 border-t border-slate-100">
              <button
                onClick={() => setShowCreateModal(false)}
                className="px-3 py-1.5 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-lg"
              >
                Cancel
              </button>
              <button
                onClick={() => {
                  if (selectedReqId && deadlineStr) {
                    createRfqMutation.mutate({
                      requisitionId: Number(selectedReqId),
                      deadline: new Date(deadlineStr).toISOString(),
                      initialSupplierIds: selectedSuppliers,
                    });
                  }
                }}
                disabled={!selectedReqId || !deadlineStr || createRfqMutation.isPending}
                className="px-3 py-1.5 text-xs font-semibold bg-blue-600 hover:bg-blue-700 text-white rounded-lg disabled:opacity-50"
              >
                Create RFQ Draft
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
