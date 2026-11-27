import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { apiClient } from '@/lib/api';
import { useAuth } from '@/features/auth/AuthContext';
import { Requisition } from '@/types';
import { CheckCircle2, XCircle, AlertCircle, Eye, Inbox, Building, User, DollarSign } from 'lucide-react';

export const ApprovalInboxPage: React.FC = () => {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const [selectedReq, setSelectedReq] = useState<Requisition | null>(null);
  const [rejectModalOpen, setRejectModalOpen] = useState(false);
  const [rejectReason, setRejectReason] = useState('');
  const [actionError, setActionError] = useState<string | null>(null);

  // Fetch pending inbox
  const { data: inboxData, isLoading } = useQuery({
    queryKey: ['approval-inbox'],
    queryFn: () => apiClient<{ data: Requisition[] }>('/requisitions/approvals/inbox'),
    refetchInterval: 15000, // auto poll every 15s
  });
  const items = inboxData?.data || [];

  // Approve mutation
  const approveMutation = useMutation({
    mutationFn: (id: number) => apiClient(`/requisitions/${id}/approve`, {
      method: 'POST',
      body: JSON.stringify({ comment: 'Approved via inbox' }),
    }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['approval-inbox'] });
      queryClient.invalidateQueries({ queryKey: ['requisitions'] });
    },
    onError: (err: any) => setActionError(err.message),
  });

  // Reject mutation
  const rejectMutation = useMutation({
    mutationFn: (id: number) => {
      if (!rejectReason.trim()) throw new Error('Rejection reason is required');
      return apiClient(`/requisitions/${id}/reject`, {
        method: 'POST',
        body: JSON.stringify({ reason: rejectReason.trim() }),
      });
    },
    onSuccess: () => {
      setRejectModalOpen(false);
      setSelectedReq(null);
      setRejectReason('');
      queryClient.invalidateQueries({ queryKey: ['approval-inbox'] });
      queryClient.invalidateQueries({ queryKey: ['requisitions'] });
    },
    onError: (err: any) => setActionError(err.message),
  });

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Approval Inbox</h1>
          <p className="text-sm text-slate-500">
            Pending purchase requisitions requiring review and authorization from your role ({user?.role?.replace('_', ' ')}).
          </p>
        </div>
        <span className="inline-flex items-center gap-1.5 rounded-full bg-blue-50 px-3 py-1 text-xs font-semibold text-blue-700">
          <Inbox className="h-4 w-4" /> {items.length} Pending Actions
        </span>
      </div>

      {actionError && (
        <div className="flex items-center gap-2 rounded-lg bg-rose-50 p-4 text-sm text-rose-700 border border-rose-200">
          <AlertCircle className="h-4 w-4 shrink-0" />
          <span>{actionError}</span>
        </div>
      )}

      {/* Inbox List */}
      {isLoading ? (
        <div className="p-12 text-center text-slate-400">Loading pending approval inbox...</div>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-300 p-12 text-center bg-white">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-emerald-50 text-emerald-600 mb-3">
            <CheckCircle2 className="h-6 w-6" />
          </div>
          <h3 className="text-base font-semibold text-slate-900">All caught up!</h3>
          <p className="text-sm text-slate-500 mt-1">There are no pending requisitions waiting for your approval.</p>
        </div>
      ) : (
        <div className="space-y-4">
          {items.map(req => {
            const isCreator = user?.id === req.requesterId;
            return (
              <div
                key={req.id}
                className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm hover:border-slate-300 transition-all flex flex-col md:flex-row md:items-center justify-between gap-4"
              >
                <div className="space-y-2 flex-1">
                  <div className="flex items-center gap-3">
                    <Link
                      to={`/requisitions/${req.id}`}
                      className="text-base font-bold text-blue-600 hover:underline"
                    >
                      {req.requisitionNumber}
                    </Link>
                    <span className="rounded-full bg-amber-100 px-2.5 py-0.5 text-xs font-semibold text-amber-800">
                      Pending Your Review
                    </span>
                  </div>

                  <p className="text-sm font-medium text-slate-800">{req.justification}</p>

                  <div className="flex flex-wrap items-center gap-4 text-xs text-slate-500">
                    <span className="inline-flex items-center gap-1">
                      <User className="h-3.5 w-3.5 text-slate-400" /> {req.requesterName}
                    </span>
                    <span className="inline-flex items-center gap-1">
                      <Building className="h-3.5 w-3.5 text-slate-400" /> {req.departmentName}
                    </span>
                    <span className="inline-flex items-center gap-1 font-bold text-slate-900">
                      <DollarSign className="h-3.5 w-3.5 text-emerald-600" />
                      ₹{Number(req.totalAmount).toLocaleString('en-IN', { minimumFractionDigits: 2 })} {req.currency}
                    </span>
                    <span>Needed by: {req.neededBy}</span>
                  </div>
                </div>

                {/* Action buttons */}
                <div className="flex items-center gap-2 shrink-0">
                  <Link
                    to={`/requisitions/${req.id}`}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                  >
                    <Eye className="h-3.5 w-3.5" /> Full Details
                  </Link>

                  {isCreator ? (
                    <span className="text-xs text-amber-600 italic px-2">
                      BR-01: Creator cannot approve
                    </span>
                  ) : (
                    <>
                      <button
                        onClick={() => {
                          setSelectedReq(req);
                          setRejectModalOpen(true);
                        }}
                        className="inline-flex items-center gap-1 rounded-lg border border-rose-200 px-3 py-1.5 text-xs font-semibold text-rose-700 hover:bg-rose-50"
                      >
                        <XCircle className="h-3.5 w-3.5" /> Reject
                      </button>
                      <button
                        onClick={() => approveMutation.mutate(req.id)}
                        disabled={approveMutation.isPending}
                        className="inline-flex items-center gap-1 rounded-lg bg-emerald-600 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-emerald-700 disabled:opacity-50"
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" /> Approve
                      </button>
                    </>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Reject Modal */}
      {rejectModalOpen && selectedReq && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl space-y-4">
            <h3 className="text-lg font-bold text-rose-700">Reject {selectedReq.requisitionNumber}</h3>
            <p className="text-sm text-slate-600">
              Please enter the mandatory reason for rejecting this requisition.
            </p>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Rejection Reason *</label>
              <textarea
                value={rejectReason}
                onChange={e => setRejectReason(e.target.value)}
                placeholder="Reason for rejection"
                rows={3}
                className="w-full rounded-lg border border-slate-300 p-2.5 text-sm focus:border-rose-500 focus:outline-none"
              />
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button
                onClick={() => setRejectModalOpen(false)}
                className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                onClick={() => rejectMutation.mutate(selectedReq.id)}
                disabled={rejectMutation.isPending || !rejectReason.trim()}
                className="rounded-lg bg-rose-600 px-4 py-2 text-sm font-semibold text-white hover:bg-rose-700 disabled:opacity-50"
              >
                {rejectMutation.isPending ? 'Rejecting...' : 'Reject Requisition'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
