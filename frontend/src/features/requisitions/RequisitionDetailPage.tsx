import React, { useState } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { useAuth } from '@/features/auth/AuthContext';
import { Requisition } from '@/types';
import {
  ArrowLeft,
  CheckCircle2,
  XCircle,
  AlertCircle,
  Clock,
  Send,
  Ban,
  Copy,
  UserCheck,
  Building,
  Calendar,
  DollarSign
} from 'lucide-react';

export const RequisitionDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const [approveModalOpen, setApproveModalOpen] = useState(false);
  const [rejectModalOpen, setRejectModalOpen] = useState(false);
  const [cancelModalOpen, setCancelModalOpen] = useState(false);

  const [comment, setComment] = useState('');
  const [rejectReason, setRejectReason] = useState('');
  const [cancelReason, setCancelReason] = useState('');
  const [actionError, setActionError] = useState<string | null>(null);

  // Fetch requisition detail
  const { data: resData, isLoading } = useQuery({
    queryKey: ['requisition', id],
    queryFn: () => apiClient<{ data: Requisition }>(`/requisitions/${id}`),
    enabled: !!id,
  });
  const req = resData?.data;

  // Submit mutation
  const submitMutation = useMutation({
    mutationFn: () => apiClient(`/requisitions/${id}/submit`, { method: 'POST' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['requisition', id] });
      queryClient.invalidateQueries({ queryKey: ['requisitions'] });
    },
    onError: (err: any) => setActionError(err.message),
  });

  // Approve mutation
  const approveMutation = useMutation({
    mutationFn: () => apiClient(`/requisitions/${id}/approve`, {
      method: 'POST',
      body: JSON.stringify({ comment: comment.trim() }),
    }),
    onSuccess: () => {
      setApproveModalOpen(false);
      setComment('');
      queryClient.invalidateQueries({ queryKey: ['requisition', id] });
      queryClient.invalidateQueries({ queryKey: ['requisitions'] });
    },
    onError: (err: any) => setActionError(err.message),
  });

  // Reject mutation
  const rejectMutation = useMutation({
    mutationFn: () => {
      if (!rejectReason.trim()) throw new Error('Rejection reason is mandatory');
      return apiClient(`/requisitions/${id}/reject`, {
        method: 'POST',
        body: JSON.stringify({ reason: rejectReason.trim() }),
      });
    },
    onSuccess: () => {
      setRejectModalOpen(false);
      setRejectReason('');
      queryClient.invalidateQueries({ queryKey: ['requisition', id] });
      queryClient.invalidateQueries({ queryKey: ['requisitions'] });
    },
    onError: (err: any) => setActionError(err.message),
  });

  // Cancel mutation
  const cancelMutation = useMutation({
    mutationFn: () => apiClient(`/requisitions/${id}/cancel`, {
      method: 'POST',
      body: JSON.stringify({ reason: cancelReason.trim() }),
    }),
    onSuccess: () => {
      setCancelModalOpen(false);
      setCancelReason('');
      queryClient.invalidateQueries({ queryKey: ['requisition', id] });
      queryClient.invalidateQueries({ queryKey: ['requisitions'] });
    },
    onError: (err: any) => setActionError(err.message),
  });

  // Clone mutation
  const cloneMutation = useMutation({
    mutationFn: () => apiClient<{ data: { id: number } }>(`/requisitions/${id}/clone`, { method: 'POST' }),
    onSuccess: (res) => {
      queryClient.invalidateQueries({ queryKey: ['requisitions'] });
      navigate(`/requisitions/${res.data.id}`);
    },
    onError: (err: any) => setActionError(err.message),
  });

  if (isLoading || !req) {
    return <div className="p-8 text-center text-slate-500">Loading requisition details...</div>;
  }

  // Find active pending step
  const activePendingStep = req.approvalSteps?.find(s => s.status === 'PENDING');
  const isCreator = user?.id === req.requesterId;
  const canApprove = activePendingStep && !isCreator && (
    user?.role === activePendingStep.approverRole || user?.role === 'SUPER_ADMIN'
  );

  return (
    <div className="space-y-6 max-w-6xl mx-auto">
      {/* Back button and Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div className="flex items-center gap-3">
          <Link
            to="/requisitions"
            className="rounded-lg p-2 text-slate-400 hover:bg-slate-100 hover:text-slate-600 transition-colors"
          >
            <ArrowLeft className="h-5 w-5" />
          </Link>
          <div>
            <div className="flex items-center gap-3">
              <h1 className="text-2xl font-bold text-slate-900">{req.requisitionNumber}</h1>
              <span className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                req.status === 'APPROVED' ? 'bg-emerald-100 text-emerald-800' :
                req.status === 'PENDING_APPROVAL' ? 'bg-amber-100 text-amber-800' :
                req.status === 'REJECTED' ? 'bg-rose-100 text-rose-800' :
                req.status === 'CANCELLED' ? 'bg-zinc-100 text-zinc-600' : 'bg-slate-100 text-slate-700'
              }`}>
                {req.status.replace('_', ' ')}
              </span>
            </div>
            <p className="text-xs text-slate-500 mt-0.5">Created on {new Date(req.createdAt).toLocaleDateString()}</p>
          </div>
        </div>

        {/* Action Buttons */}
        <div className="flex items-center gap-2">
          {req.status === 'DRAFT' && (
            <button
              onClick={() => submitMutation.mutate()}
              disabled={submitMutation.isPending}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-blue-700 disabled:opacity-50"
            >
              <Send className="h-4 w-4" /> Submit for Approval
            </button>
          )}

          {canApprove && (
            <>
              <button
                onClick={() => setRejectModalOpen(true)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-rose-300 px-4 py-2 text-sm font-semibold text-rose-700 hover:bg-rose-50"
              >
                <XCircle className="h-4 w-4" /> Reject
              </button>
              <button
                onClick={() => setApproveModalOpen(true)}
                className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-emerald-700"
              >
                <CheckCircle2 className="h-4 w-4" /> Approve Step ({activePendingStep?.approverRole})
              </button>
            </>
          )}

          {(req.status === 'DRAFT' || req.status === 'PENDING_APPROVAL' || req.status === 'APPROVED') && (
            <button
              onClick={() => setCancelModalOpen(true)}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 px-3.5 py-2 text-sm font-medium text-slate-700 hover:bg-slate-100"
            >
              <Ban className="h-4 w-4" /> Cancel
            </button>
          )}

          {(req.status === 'REJECTED' || req.status === 'CANCELLED') && (
            <button
              onClick={() => cloneMutation.mutate()}
              disabled={cloneMutation.isPending}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-600 px-4 py-2 text-sm font-semibold text-white shadow-sm hover:bg-blue-700 disabled:opacity-50"
            >
              <Copy className="h-4 w-4" /> Clone Requisition
            </button>
          )}
        </div>
      </div>

      {actionError && (
        <div className="flex items-center gap-2 rounded-lg bg-rose-50 p-4 text-sm text-rose-700 border border-rose-200">
          <AlertCircle className="h-4 w-4 shrink-0" />
          <span>{actionError}</span>
        </div>
      )}

      {/* Overview Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-4 gap-4">
        <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm flex items-center gap-3">
          <div className="rounded-lg bg-blue-50 p-2.5 text-blue-600"><UserCheck className="h-5 w-5" /></div>
          <div>
            <p className="text-xs text-slate-400">Requester</p>
            <p className="text-sm font-semibold text-slate-900">{req.requesterName}</p>
          </div>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm flex items-center gap-3">
          <div className="rounded-lg bg-purple-50 p-2.5 text-purple-600"><Building className="h-5 w-5" /></div>
          <div>
            <p className="text-xs text-slate-400">Department</p>
            <p className="text-sm font-semibold text-slate-900">{req.departmentName}</p>
          </div>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm flex items-center gap-3">
          <div className="rounded-lg bg-amber-50 p-2.5 text-amber-600"><Calendar className="h-5 w-5" /></div>
          <div>
            <p className="text-xs text-slate-400">Needed By</p>
            <p className="text-sm font-semibold text-slate-900">{req.neededBy}</p>
          </div>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm flex items-center gap-3">
          <div className="rounded-lg bg-emerald-50 p-2.5 text-emerald-600"><DollarSign className="h-5 w-5" /></div>
          <div>
            <p className="text-xs text-slate-400">Total Amount</p>
            <p className="text-sm font-bold text-slate-900">
              ₹{Number(req.totalAmount).toLocaleString('en-IN', { minimumFractionDigits: 2 })} {req.currency}
            </p>
          </div>
        </div>
      </div>

      {/* Justification Box */}
      <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <h2 className="text-sm font-semibold text-slate-900 mb-2">Business Justification</h2>
        <p className="text-sm text-slate-700 leading-relaxed bg-slate-50 rounded-lg p-3 border border-slate-100">
          {req.justification}
        </p>
      </div>

      {/* Items Table */}
      <div className="rounded-xl border border-slate-200 bg-white shadow-sm overflow-hidden">
        <div className="border-b border-slate-200 px-6 py-4">
          <h2 className="text-base font-semibold text-slate-900">Line Items ({req.items?.length || 0})</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm text-slate-600">
            <thead className="bg-slate-50 text-xs font-semibold uppercase text-slate-500 border-b border-slate-200">
              <tr>
                <th className="px-6 py-3">Category</th>
                <th className="px-6 py-3">Item Description</th>
                <th className="px-6 py-3 text-center">Quantity</th>
                <th className="px-6 py-3 text-right">Unit Price</th>
                <th className="px-6 py-3 text-right">Line Total</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {req.items?.map((item, index) => (
                <tr key={index} className="hover:bg-slate-50/50">
                  <td className="px-6 py-3.5 font-medium text-slate-800">{item.categoryName || 'General'}</td>
                  <td className="px-6 py-3.5 text-slate-900 font-medium">{item.name}</td>
                  <td className="px-6 py-3.5 text-center">{item.quantity}</td>
                  <td className="px-6 py-3.5 text-right font-mono">
                    ₹{Number(item.estimatedPrice).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
                  </td>
                  <td className="px-6 py-3.5 text-right font-mono font-semibold text-slate-900">
                    ₹{((item.quantity || 0) * (item.estimatedPrice || 0)).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
                  </td>
                </tr>
              ))}
            </tbody>
            <tfoot className="border-t border-slate-200 bg-slate-50 font-semibold text-slate-900">
              <tr>
                <td colSpan={4} className="px-6 py-3 text-right">Total Estimated Value:</td>
                <td className="px-6 py-3 text-right font-bold text-base text-blue-600">
                  ₹{Number(req.totalAmount).toLocaleString('en-IN', { minimumFractionDigits: 2 })}
                </td>
              </tr>
            </tfoot>
          </table>
        </div>
      </div>

      {/* Visual Approval Timeline */}
      <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <h2 className="text-base font-semibold text-slate-900 mb-4">Approval Chain & Workflow Timeline</h2>
        {(!req.approvalSteps || req.approvalSteps.length === 0) ? (
          <p className="text-sm text-slate-400 italic">No approval steps generated yet. (Requisition in DRAFT status)</p>
        ) : (
          <div className="space-y-4">
            {req.approvalSteps.map((step, index) => {
              const isApproved = step.status === 'APPROVED';
              const isRejected = step.status === 'REJECTED';

              return (
                <div key={step.id || index} className="flex items-start gap-4 p-4 rounded-xl border border-slate-100 bg-slate-50/50">
                  <div className={`mt-0.5 rounded-full p-2 ${
                    isApproved ? 'bg-emerald-100 text-emerald-700' :
                    isRejected ? 'bg-rose-100 text-rose-700' :
                    'bg-amber-100 text-amber-700'
                  }`}>
                    {isApproved ? <CheckCircle2 className="h-5 w-5" /> :
                     isRejected ? <XCircle className="h-5 w-5" /> :
                     <Clock className="h-5 w-5" />}
                  </div>

                  <div className="flex-1">
                    <div className="flex items-center justify-between">
                      <p className="text-sm font-bold text-slate-900">
                        Step {step.sequence}: {step.approverRole.replace('_', ' ')}
                      </p>
                      <span className={`text-xs font-semibold px-2.5 py-0.5 rounded-full ${
                        isApproved ? 'bg-emerald-100 text-emerald-800' :
                        isRejected ? 'bg-rose-100 text-rose-800' :
                        'bg-amber-100 text-amber-800'
                      }`}>
                        {step.status}
                      </span>
                    </div>

                    {step.comment && (
                      <p className="text-xs text-slate-600 mt-1 italic">
                        "{step.comment}"
                      </p>
                    )}

                    <div className="flex items-center gap-4 text-xs text-slate-400 mt-2">
                      {step.decidedAt && <span>Decided: {new Date(step.decidedAt).toLocaleString()}</span>}
                      <span>Due: {new Date(step.dueAt).toLocaleString()}</span>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Approve Modal */}
      {approveModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl space-y-4">
            <h3 className="text-lg font-bold text-slate-900">Confirm Requisition Step Approval</h3>
            <p className="text-sm text-slate-600">
              You are approving Step {activePendingStep?.sequence} as {activePendingStep?.approverRole}.
            </p>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Approval Comment (Optional)</label>
              <textarea
                value={comment}
                onChange={e => setComment(e.target.value)}
                placeholder="e.g. Budget verified, approved for procurement"
                rows={3}
                className="w-full rounded-lg border border-slate-300 p-2.5 text-sm focus:border-blue-500 focus:outline-none"
              />
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button
                onClick={() => setApproveModalOpen(false)}
                className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                onClick={() => approveMutation.mutate()}
                disabled={approveMutation.isPending}
                className="rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white hover:bg-emerald-700"
              >
                {approveMutation.isPending ? 'Approving...' : 'Confirm Approval'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Reject Modal */}
      {rejectModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl space-y-4">
            <h3 className="text-lg font-bold text-rose-700">Reject Purchase Requisition</h3>
            <p className="text-sm text-slate-600">
              Please provide the mandatory rejection reason. The requester will be notified to revise or clone.
            </p>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Rejection Reason *</label>
              <textarea
                value={rejectReason}
                onChange={e => setRejectReason(e.target.value)}
                placeholder="e.g. Price exceeds current quarter hardware allocation; please adjust item specs"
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
                onClick={() => rejectMutation.mutate()}
                disabled={rejectMutation.isPending || !rejectReason.trim()}
                className="rounded-lg bg-rose-600 px-4 py-2 text-sm font-semibold text-white hover:bg-rose-700 disabled:opacity-50"
              >
                {rejectMutation.isPending ? 'Rejecting...' : 'Reject Requisition'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Cancel Modal */}
      {cancelModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl space-y-4">
            <h3 className="text-lg font-bold text-slate-900">Cancel Requisition</h3>
            <p className="text-sm text-slate-600">
              Cancelling will release any reserved departmental budget per BR-22.
            </p>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">Cancellation Reason (Optional)</label>
              <textarea
                value={cancelReason}
                onChange={e => setCancelReason(e.target.value)}
                placeholder="e.g. Project scope changed, items no longer needed"
                rows={3}
                className="w-full rounded-lg border border-slate-300 p-2.5 text-sm focus:border-blue-500 focus:outline-none"
              />
            </div>
            <div className="flex justify-end gap-2 pt-2">
              <button
                onClick={() => setCancelModalOpen(false)}
                className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Keep Requisition
              </button>
              <button
                onClick={() => cancelMutation.mutate()}
                disabled={cancelMutation.isPending}
                className="rounded-lg bg-zinc-800 px-4 py-2 text-sm font-semibold text-white hover:bg-black"
              >
                {cancelMutation.isPending ? 'Cancelling...' : 'Confirm Cancellation'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
