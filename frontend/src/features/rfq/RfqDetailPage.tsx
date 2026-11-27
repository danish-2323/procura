import React, { useState } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { Rfq, Quotation, Supplier } from '@/types';
import { 
  ArrowLeft, 
  Clock, 
  Award, 
  CheckCircle2, 
  Sliders, 
  Users, 
  Package
} from 'lucide-react';

export const RfqDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [priceWeight, setPriceWeight] = useState('0.50');
  const [deliveryWeight, setDeliveryWeight] = useState('0.30');
  const [qualityWeight, setQualityWeight] = useState('0.20');
  const [showAwardModal, setShowAwardModal] = useState(false);
  const [selectedQuoteId, setSelectedQuoteId] = useState<number | null>(null);
  const [awardJustification, setAwardJustification] = useState('');
  const [inviteSupplierId, setInviteSupplierId] = useState<number | ''>('');

  // 1. Fetch RFQ
  const { data: rfq, isLoading: rfqLoading } = useQuery<Rfq>({
    queryKey: ['rfq', id],
    queryFn: async () => {
      const res = await apiClient<{ data: Rfq }>(`/rfqs/${id}`);
      return res.data;
    },
  });

  // 2. Fetch Quotations for RFQ
  const { data: quotations } = useQuery<Quotation[]>({
    queryKey: ['rfq-quotations', id],
    queryFn: async () => {
      const res = await apiClient<{ data: Quotation[] }>(`/rfqs/${id}/quotations`);
      return res.data;
    },
  });

  // 3. Fetch Eligible Suppliers for Invitation
  const { data: eligibleSuppliers } = useQuery<Supplier[]>({
    queryKey: ['eligible-suppliers'],
    queryFn: async () => {
      const res = await apiClient<{ data: Supplier[] }>('/suppliers/eligible');
      return res.data;
    },
  });

  // Mutations
  const publishMutation = useMutation({
    mutationFn: async () => apiClient(`/rfqs/${id}/publish`, { method: 'POST' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['rfq', id] });
    },
  });

  const closeMutation = useMutation({
    mutationFn: async () => apiClient(`/rfqs/${id}/close`, { method: 'POST' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['rfq', id] });
    },
  });

  const inviteMutation = useMutation({
    mutationFn: async (supId: number) => apiClient(`/rfqs/${id}/invite?supplierId=${supId}`, { method: 'POST' }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['rfq', id] });
      setInviteSupplierId('');
    },
  });

  const evaluateMutation = useMutation({
    mutationFn: async () => {
      return apiClient(`/rfqs/${id}/evaluate`, {
        method: 'POST',
        body: JSON.stringify({
          priceWeight: parseFloat(priceWeight),
          deliveryWeight: parseFloat(deliveryWeight),
          qualityWeight: parseFloat(qualityWeight),
        }),
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['rfq-quotations', id] });
    },
  });

  const awardMutation = useMutation({
    mutationFn: async (payload: { quotationId: number; justification: string }) => {
      return apiClient(`/rfqs/${id}/award`, {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['rfq', id] });
      queryClient.invalidateQueries({ queryKey: ['rfq-quotations', id] });
      setShowAwardModal(false);
    },
  });

  if (rfqLoading || !rfq) {
    return <div className="p-8 text-center text-xs text-slate-400">Loading RFQ workspace...</div>;
  }

  // Sort quotations by score descending if available, else by total amount
  const sortedQuotations = [...(quotations || [])].sort((a, b) => {
    if (a.score && b.score) {
      return b.score.totalScore - a.score.totalScore;
    }
    return a.totalAmount - b.totalAmount;
  });

  return (
    <div className="space-y-6">
      {/* Back button & Header */}
      <div className="flex items-center justify-between">
        <button
          onClick={() => navigate('/sourcing')}
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-500 hover:text-slate-900 transition"
        >
          <ArrowLeft className="w-4 h-4" />
          Back to RFQs & Sourcing
        </button>

        <div className="flex items-center gap-2">
          {rfq.status === 'DRAFT' && (
            <button
              onClick={() => publishMutation.mutate()}
              disabled={!rfq.invitedSupplierIds?.length || publishMutation.isPending}
              className="px-3 py-1.5 bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold rounded-lg shadow-sm transition disabled:opacity-40"
            >
              Publish RFQ
            </button>
          )}
          {rfq.status === 'PUBLISHED' && (
            <button
              onClick={() => closeMutation.mutate()}
              disabled={closeMutation.isPending}
              className="px-3 py-1.5 bg-amber-600 hover:bg-amber-700 text-white text-xs font-semibold rounded-lg shadow-sm transition"
            >
              Close RFQ for Evaluation
            </button>
          )}
        </div>
      </div>

      {/* Main Info Card */}
      <div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm space-y-4">
        <div className="flex items-center justify-between border-b border-slate-100 pb-4">
          <div>
            <div className="flex items-center gap-2">
              <h1 className="text-lg font-bold text-slate-900 font-mono">{rfq.rfqNumber}</h1>
              <span className={`px-2 py-0.5 rounded text-xs font-semibold ${
                rfq.status === 'AWARDED' ? 'bg-blue-100 text-blue-800' :
                rfq.status === 'PUBLISHED' ? 'bg-emerald-100 text-emerald-800' :
                'bg-slate-100 text-slate-700'
              }`}>
                {rfq.status}
              </span>
            </div>
            <p className="text-xs text-slate-500 mt-1">
              Linked Requisition: <span className="font-semibold text-slate-800 font-mono">{rfq.requisitionNumber}</span>
            </p>
          </div>

          <div className="text-right">
            <div className="text-xs text-slate-500 flex items-center gap-1 justify-end">
              <Clock className="w-3.5 h-3.5 text-slate-400" />
              Submission Deadline (UTC):
            </div>
            <div className="text-sm font-semibold text-slate-800 mt-0.5">
              {new Date(rfq.deadline).toLocaleString()}
            </div>
          </div>
        </div>

        {/* RFQ Items */}
        <div>
          <h2 className="text-xs font-bold text-slate-700 uppercase tracking-wide mb-2 flex items-center gap-1">
            <Package className="w-4 h-4 text-blue-600" />
            Specified Line Items
          </h2>
          <div className="border border-slate-200 rounded-xl overflow-hidden">
            <table className="w-full text-left text-xs text-slate-600">
              <thead className="bg-slate-50 border-b border-slate-200 text-slate-700 font-semibold uppercase">
                <tr>
                  <th className="px-4 py-2.5">Item Description</th>
                  <th className="px-4 py-2.5">Category</th>
                  <th className="px-4 py-2.5 text-right">Required Quantity</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {rfq.items.map((item) => (
                  <tr key={item.id}>
                    <td className="px-4 py-2.5 font-semibold text-slate-800">{item.itemName}</td>
                    <td className="px-4 py-2.5">{item.categoryName || 'General Goods'}</td>
                    <td className="px-4 py-2.5 text-right font-mono font-semibold">{item.quantity}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        {/* Invited Suppliers & Add more */}
        <div>
          <div className="flex items-center justify-between mb-2">
            <h2 className="text-xs font-bold text-slate-700 uppercase tracking-wide flex items-center gap-1">
              <Users className="w-4 h-4 text-blue-600" />
              Invited Vendors ({rfq.invitedSupplierIds?.length || 0})
            </h2>
            {(rfq.status === 'DRAFT' || rfq.status === 'PUBLISHED') && (
              <div className="flex items-center gap-2">
                <select
                  value={inviteSupplierId}
                  onChange={(e) => setInviteSupplierId(Number(e.target.value) || '')}
                  className="text-xs px-2 py-1 rounded border border-slate-200 focus:outline-none"
                >
                  <option value="">-- Invite Additional Vendor (BR-09) --</option>
                  {eligibleSuppliers?.filter(s => !rfq.invitedSupplierIds?.includes(s.id)).map(s => (
                    <option key={s.id} value={s.id}>
                      {s.companyName} (★ {s.ratingAvg.toFixed(1)})
                    </option>
                  ))}
                </select>
                <button
                  onClick={() => inviteSupplierId && inviteMutation.mutate(Number(inviteSupplierId))}
                  disabled={!inviteSupplierId || inviteMutation.isPending}
                  className="px-2.5 py-1 bg-slate-800 hover:bg-slate-900 text-white text-xs font-semibold rounded disabled:opacity-50"
                >
                  Invite
                </button>
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Quotation Matrix & Evaluation Section */}
      <div className="bg-white p-6 rounded-2xl border border-slate-200 shadow-sm space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 pb-4">
          <div>
            <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
              <Sliders className="w-5 h-5 text-blue-600" />
              Quotation Evaluation Matrix & Awarding
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Multi-criteria comparative analysis: Price scoring, Lead Time delivery scoring, and Supplier Rating quality scoring.
            </p>
          </div>

          {/* Scoring Weight Controls */}
          <div className="flex items-center gap-3 bg-slate-50 p-2 rounded-xl border border-slate-200 text-xs">
            <span className="font-semibold text-slate-700">Weights:</span>
            <div className="flex items-center gap-1">
              <span className="text-slate-500">Price:</span>
              <input
                type="number"
                step="0.05"
                min="0"
                max="1"
                value={priceWeight}
                onChange={(e) => setPriceWeight(e.target.value)}
                className="w-14 px-1.5 py-0.5 text-center font-mono border rounded"
              />
            </div>
            <div className="flex items-center gap-1">
              <span className="text-slate-500">Delivery:</span>
              <input
                type="number"
                step="0.05"
                min="0"
                max="1"
                value={deliveryWeight}
                onChange={(e) => setDeliveryWeight(e.target.value)}
                className="w-14 px-1.5 py-0.5 text-center font-mono border rounded"
              />
            </div>
            <div className="flex items-center gap-1">
              <span className="text-slate-500">Quality:</span>
              <input
                type="number"
                step="0.05"
                min="0"
                max="1"
                value={qualityWeight}
                onChange={(e) => setQualityWeight(e.target.value)}
                className="w-14 px-1.5 py-0.5 text-center font-mono border rounded"
              />
            </div>
            <button
              onClick={() => evaluateMutation.mutate()}
              disabled={evaluateMutation.isPending || !quotations?.length}
              className="px-2.5 py-1 bg-blue-600 hover:bg-blue-700 text-white font-semibold rounded text-xs disabled:opacity-50"
            >
              Recalculate Scores
            </button>
          </div>
        </div>

        {/* Quotation Comparison Cards / Table */}
        {sortedQuotations.length === 0 ? (
          <div className="text-center py-10 text-slate-400 text-xs border border-dashed border-slate-200 rounded-xl">
            No quotations submitted yet by invited vendors.
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
            {sortedQuotations.map((quote, idx) => {
              const isWinner = quote.status === 'SELECTED';
              return (
                <div
                  key={quote.id}
                  className={`p-5 rounded-xl border flex flex-col justify-between transition ${
                    isWinner
                      ? 'border-blue-500 bg-blue-50/20 ring-2 ring-blue-500/20'
                      : 'border-slate-200 bg-white hover:border-slate-300'
                  }`}
                >
                  <div className="space-y-3">
                    <div className="flex items-start justify-between">
                      <div>
                        <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider">
                          Rank #{idx + 1}
                        </span>
                        <h3 className="font-bold text-slate-900 text-sm">{quote.supplierName}</h3>
                      </div>
                      <span className={`px-2 py-0.5 rounded text-[11px] font-bold ${
                        isWinner ? 'bg-blue-600 text-white' :
                        quote.status === 'REJECTED' ? 'bg-rose-100 text-rose-800' :
                        'bg-slate-100 text-slate-700'
                      }`}>
                        {quote.status}
                      </span>
                    </div>

                    <div className="p-3 bg-slate-50 rounded-lg space-y-1 text-xs">
                      <div className="flex justify-between">
                        <span className="text-slate-500">Total Price:</span>
                        <span className="font-mono font-bold text-slate-900">₹{quote.totalAmount.toLocaleString()}</span>
                      </div>
                      <div className="flex justify-between">
                        <span className="text-slate-500">Max Lead Time:</span>
                        <span className="font-semibold text-slate-800">
                          {Math.max(...(quote.items?.map(i => i.leadTimeDays) || [0]))} days
                        </span>
                      </div>
                      <div className="flex justify-between">
                        <span className="text-slate-500">Submitted At:</span>
                        <span className="text-slate-600">{new Date(quote.submittedAt).toLocaleDateString()}</span>
                      </div>
                    </div>

                    {/* Score Breakdown */}
                    {quote.score && (
                      <div className="space-y-1.5 text-xs pt-1">
                        <div className="flex justify-between items-center">
                          <span className="font-semibold text-slate-700">Composite Score:</span>
                          <span className="text-sm font-bold text-blue-600 font-mono">
                            {quote.score.totalScore.toFixed(1)} / 100
                          </span>
                        </div>
                        <div className="grid grid-cols-3 gap-1 text-[11px] text-center">
                          <div className="bg-slate-100 p-1 rounded">
                            <div className="text-slate-400 text-[9px]">Price</div>
                            <div className="font-bold text-slate-700">{quote.score.priceScore.toFixed(0)}</div>
                          </div>
                          <div className="bg-slate-100 p-1 rounded">
                            <div className="text-slate-400 text-[9px]">Delivery</div>
                            <div className="font-bold text-slate-700">{quote.score.deliveryScore.toFixed(0)}</div>
                          </div>
                          <div className="bg-slate-100 p-1 rounded">
                            <div className="text-slate-400 text-[9px]">Quality</div>
                            <div className="font-bold text-slate-700">{quote.score.qualityScore.toFixed(0)}</div>
                          </div>
                        </div>
                      </div>
                    )}
                  </div>

                  <div className="pt-4 mt-3 border-t border-slate-100">
                    {rfq.status !== 'AWARDED' && (
                      <button
                        onClick={() => {
                          setSelectedQuoteId(quote.id);
                          setShowAwardModal(true);
                        }}
                        className="w-full py-2 bg-blue-600 hover:bg-blue-700 text-white font-semibold text-xs rounded-lg shadow-sm transition flex items-center justify-center gap-1.5"
                      >
                        <Award className="w-4 h-4" />
                        Award RFQ to this Vendor
                      </button>
                    )}
                    {isWinner && (
                      <div className="flex items-center justify-center gap-1.5 text-xs font-bold text-blue-600 py-1">
                        <CheckCircle2 className="w-4 h-4" />
                        Selected Winning Quotation
                      </div>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Award RFQ Modal */}
      {showAwardModal && selectedQuoteId && (
        <div className="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl border border-slate-200 max-w-md w-full p-6 shadow-xl space-y-4">
            <h2 className="text-base font-bold text-slate-900 flex items-center gap-2">
              <Award className="w-5 h-5 text-blue-600" />
              Confirm Vendor Award
            </h2>
            <p className="text-xs text-slate-500">
              Awarding this quotation will lock the RFQ as <span className="font-bold text-blue-600">AWARDED</span>, reject alternative vendor quotations, and prepare for Purchase Order issuance (Phase 4).
            </p>
            <div className="space-y-3 text-xs">
              <div>
                <label className="font-semibold text-slate-700 block mb-1">
                  Procurement Justification
                </label>
                <textarea
                  rows={3}
                  value={awardJustification}
                  onChange={(e) => setAwardJustification(e.target.value)}
                  placeholder="e.g. Lowest compliant commercial offer with proven on-time delivery record."
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 focus:outline-none focus:border-blue-600"
                />
              </div>
            </div>
            <div className="flex items-center justify-end gap-2 pt-3 border-t border-slate-100">
              <button
                onClick={() => setShowAwardModal(false)}
                className="px-3 py-1.5 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-lg"
              >
                Cancel
              </button>
              <button
                onClick={() => awardMutation.mutate({
                  quotationId: selectedQuoteId,
                  justification: awardJustification,
                })}
                disabled={awardMutation.isPending}
                className="px-3 py-1.5 text-xs font-semibold bg-blue-600 hover:bg-blue-700 text-white rounded-lg disabled:opacity-50"
              >
                Confirm & Issue Award
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
