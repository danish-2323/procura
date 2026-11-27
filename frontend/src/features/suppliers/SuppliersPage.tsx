import React, { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';
import { Supplier, PagedResponse, SupplierStatus } from '@/types';
import { 
  Building2, 
  Search, 
  Plus, 
  ShieldCheck, 
  ShieldAlert, 
  Ban, 
  FileText, 
  Upload, 
  XCircle, 
  Star 
} from 'lucide-react';

export const SuppliersPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [searchTerm, setSearchTerm] = useState('');
  const [statusFilter, setStatusFilter] = useState<string>('ALL');
  const [selectedSupplier, setSelectedSupplier] = useState<Supplier | null>(null);
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [showDocModal, setShowDocModal] = useState(false);

  // Form states
  const [companyName, setCompanyName] = useState('');
  const [email, setEmail] = useState('');
  const [taxId, setTaxId] = useState('');

  // Doc form states
  const [docType, setDocType] = useState('GST_CERTIFICATE');
  const [docStorageKey, setDocStorageKey] = useState('');
  const [docExpiresOn, setDocExpiresOn] = useState('');

  const { data: pagedData, isLoading } = useQuery<PagedResponse<Supplier>>({
    queryKey: ['suppliers', statusFilter, searchTerm],
    queryFn: async () => {
      const params = new URLSearchParams();
      if (statusFilter !== 'ALL') params.append('status', statusFilter);
      if (searchTerm) params.append('search', searchTerm);
      const res = await apiClient<{ data: PagedResponse<Supplier> }>(`/suppliers?${params.toString()}`);
      return res.data;
    },
  });

  const createSupplierMutation = useMutation({
    mutationFn: async (payload: { companyName: string; email: string; taxId: string }) => {
      return apiClient('/suppliers', {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['suppliers'] });
      setShowCreateModal(false);
      setCompanyName('');
      setEmail('');
      setTaxId('');
    },
  });

  const verifyMutation = useMutation({
    mutationFn: async (id: number) => {
      return apiClient(`/suppliers/${id}/verify`, { method: 'POST' });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['suppliers'] });
      if (selectedSupplier) {
        reloadSelected(selectedSupplier.id);
      }
    },
  });

  const blacklistMutation = useMutation({
    mutationFn: async ({ id, blacklisted }: { id: number; blacklisted: boolean }) => {
      return apiClient(`/suppliers/${id}/blacklist?blacklisted=${blacklisted}`, { method: 'POST' });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['suppliers'] });
      if (selectedSupplier) {
        reloadSelected(selectedSupplier.id);
      }
    },
  });

  const uploadDocMutation = useMutation({
    mutationFn: async (payload: { supplierId: number; type: string; storageKey: string; expiresOn: string }) => {
      return apiClient(`/suppliers/${payload.supplierId}/documents`, {
        method: 'POST',
        body: JSON.stringify({
          type: payload.type,
          storageKey: payload.storageKey,
          expiresOn: payload.expiresOn,
        }),
      });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['suppliers'] });
      setShowDocModal(false);
      setDocStorageKey('');
      setDocExpiresOn('');
      if (selectedSupplier) {
        reloadSelected(selectedSupplier.id);
      }
    },
  });

  const verifyDocMutation = useMutation({
    mutationFn: async (docId: number) => {
      return apiClient(`/suppliers/documents/${docId}/verify`, { method: 'POST' });
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['suppliers'] });
      if (selectedSupplier) {
        reloadSelected(selectedSupplier.id);
      }
    },
  });

  const reloadSelected = async (id: number) => {
    try {
      const res = await apiClient<{ data: Supplier }>(`/suppliers/${id}`);
      setSelectedSupplier(res.data);
    } catch {
      // ignore
    }
  };

  const getStatusBadge = (status: SupplierStatus, blacklisted: boolean) => {
    if (blacklisted) {
      return (
        <span className="inline-flex items-center px-2 py-0.5 rounded text-xs font-semibold bg-red-100 text-red-800">
          <Ban className="w-3 h-3 mr-1" /> Blacklisted
        </span>
      );
    }
    switch (status) {
      case 'VERIFIED':
        return (
          <span className="inline-flex items-center px-2 py-0.5 rounded text-xs font-semibold bg-emerald-100 text-emerald-800">
            <ShieldCheck className="w-3 h-3 mr-1" /> Verified
          </span>
        );
      case 'RESTRICTED':
        return (
          <span className="inline-flex items-center px-2 py-0.5 rounded text-xs font-semibold bg-amber-100 text-amber-800">
            <ShieldAlert className="w-3 h-3 mr-1" /> Restricted (BR-31)
          </span>
        );
      case 'REJECTED':
        return (
          <span className="inline-flex items-center px-2 py-0.5 rounded text-xs font-semibold bg-rose-100 text-rose-800">
            <XCircle className="w-3 h-3 mr-1" /> Rejected
          </span>
        );
      default:
        return (
          <span className="inline-flex items-center px-2 py-0.5 rounded text-xs font-semibold bg-slate-100 text-slate-800">
            Pending
          </span>
        );
    }
  };

  return (
    <div className="space-y-6">
      {/* Top Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-xl font-bold text-slate-900 tracking-tight flex items-center gap-2">
            <Building2 className="w-6 h-6 text-blue-600" />
            Supplier Management & Directory
          </h1>
          <p className="text-xs text-slate-500 mt-1">
            Maintain supplier profiles, compliance certificates, verification lifecycle, and document expiry (BR-09, BR-31).
          </p>
        </div>
        <button
          onClick={() => setShowCreateModal(true)}
          className="inline-flex items-center gap-1.5 px-3 py-2 bg-blue-600 hover:bg-blue-700 text-white text-xs font-semibold rounded-lg shadow-sm transition"
        >
          <Plus className="w-4 h-4" />
          Onboard New Supplier
        </button>
      </div>

      {/* Filter and Search Bar */}
      <div className="bg-white p-4 rounded-xl border border-slate-200 shadow-sm flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-2 flex-1 min-w-[260px]">
          <Search className="w-4 h-4 text-slate-400" />
          <input
            type="text"
            placeholder="Search suppliers by company name, email, or tax ID..."
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="w-full text-xs text-slate-800 focus:outline-none bg-transparent"
          />
        </div>

        <div className="flex items-center gap-2">
          <span className="text-xs font-semibold text-slate-500">Status:</span>
          {['ALL', 'VERIFIED', 'PENDING', 'RESTRICTED', 'REJECTED'].map((st) => (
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
              <th className="px-4 py-3">Company Name</th>
              <th className="px-4 py-3">Tax ID</th>
              <th className="px-4 py-3">Email Contact</th>
              <th className="px-4 py-3">Rating</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100 font-medium">
            {isLoading ? (
              <tr>
                <td colSpan={6} className="text-center py-8 text-slate-400">Loading suppliers...</td>
              </tr>
            ) : pagedData?.content?.length === 0 ? (
              <tr>
                <td colSpan={6} className="text-center py-8 text-slate-400">No suppliers found matching criteria.</td>
              </tr>
            ) : (
              pagedData?.content?.map((supplier) => (
                <tr key={supplier.id} className="hover:bg-slate-50/80 transition">
                  <td className="px-4 py-3 font-semibold text-slate-900">{supplier.companyName}</td>
                  <td className="px-4 py-3 font-mono text-slate-600">{supplier.taxId}</td>
                  <td className="px-4 py-3">{supplier.email}</td>
                  <td className="px-4 py-3">
                    <span className="inline-flex items-center gap-1 font-semibold text-amber-600">
                      <Star className="w-3.5 h-3.5 fill-amber-400 text-amber-400" />
                      {supplier.ratingAvg ? supplier.ratingAvg.toFixed(1) : '0.0'}
                    </span>
                  </td>
                  <td className="px-4 py-3">{getStatusBadge(supplier.verificationStatus, supplier.blacklisted)}</td>
                  <td className="px-4 py-3 text-right space-x-2">
                    <button
                      onClick={() => {
                        setSelectedSupplier(supplier);
                        reloadSelected(supplier.id);
                      }}
                      className="px-2.5 py-1 text-xs font-semibold bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-md transition"
                    >
                      View & Manage
                    </button>
                    {supplier.verificationStatus === 'PENDING' && (
                      <button
                        onClick={() => verifyMutation.mutate(supplier.id)}
                        className="px-2.5 py-1 text-xs font-semibold bg-emerald-600 hover:bg-emerald-700 text-white rounded-md transition"
                      >
                        Verify
                      </button>
                    )}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {/* Selected Supplier Details Modal / Flyout */}
      {selectedSupplier && (
        <div className="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl border border-slate-200 max-w-2xl w-full p-6 shadow-xl space-y-6 max-h-[90vh] overflow-y-auto">
            <div className="flex items-center justify-between border-b border-slate-100 pb-4">
              <div>
                <h2 className="text-base font-bold text-slate-900">{selectedSupplier.companyName}</h2>
                <p className="text-xs text-slate-500 font-mono mt-0.5">Tax ID: {selectedSupplier.taxId} | {selectedSupplier.email}</p>
              </div>
              <button
                onClick={() => setSelectedSupplier(null)}
                className="text-slate-400 hover:text-slate-700 text-sm font-semibold"
              >
                ✕
              </button>
            </div>

            {/* Quick Actions */}
            <div className="flex flex-wrap items-center gap-2">
              {selectedSupplier.verificationStatus !== 'VERIFIED' && (
                <button
                  onClick={() => verifyMutation.mutate(selectedSupplier.id)}
                  disabled={verifyMutation.isPending}
                  className="px-3 py-1.5 bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-semibold rounded-lg flex items-center gap-1.5"
                >
                  <ShieldCheck className="w-3.5 h-3.5" />
                  Verify Supplier
                </button>
              )}

              <button
                onClick={() => blacklistMutation.mutate({ id: selectedSupplier.id, blacklisted: !selectedSupplier.blacklisted })}
                className={`px-3 py-1.5 text-xs font-semibold rounded-lg flex items-center gap-1.5 ${
                  selectedSupplier.blacklisted
                    ? 'bg-slate-200 text-slate-700 hover:bg-slate-300'
                    : 'bg-red-600 hover:bg-red-700 text-white'
                }`}
              >
                <Ban className="w-3.5 h-3.5" />
                {selectedSupplier.blacklisted ? 'Remove from Blacklist' : 'Blacklist Supplier'}
              </button>

              <button
                onClick={() => setShowDocModal(true)}
                className="px-3 py-1.5 bg-blue-600 hover:bg-blue-700 text-white text-xs font-semibold rounded-lg flex items-center gap-1.5 ml-auto"
              >
                <Upload className="w-3.5 h-3.5" />
                Upload Document
              </button>
            </div>

            {/* Documents section */}
            <div>
              <h3 className="text-xs font-bold text-slate-700 uppercase tracking-wide mb-3 flex items-center gap-1.5">
                <FileText className="w-4 h-4 text-slate-500" />
                Compliance Documents & Expiry Tracking (BR-31)
              </h3>
              {selectedSupplier.documents && selectedSupplier.documents.length > 0 ? (
                <div className="space-y-2">
                  {selectedSupplier.documents.map((doc) => {
                    const isExpired = new Date(doc.expiresOn) < new Date();
                    return (
                      <div
                        key={doc.id}
                        className="p-3 rounded-lg border border-slate-200 bg-slate-50/50 flex items-center justify-between text-xs"
                      >
                        <div>
                          <div className="font-semibold text-slate-800">{doc.type}</div>
                          <div className="text-slate-500 font-mono text-[11px]">Storage Ref: {doc.storageKey}</div>
                          <div className={`mt-1 font-semibold ${isExpired ? 'text-red-600' : 'text-slate-600'}`}>
                            Expires On: {doc.expiresOn} {isExpired && '(EXPIRED - BR-31)'}
                          </div>
                        </div>
                        <div className="flex items-center gap-2">
                          <span className={`px-2 py-0.5 rounded text-[11px] font-semibold ${
                            doc.verificationStatus === 'VERIFIED'
                              ? 'bg-emerald-100 text-emerald-800'
                              : isExpired
                              ? 'bg-red-100 text-red-800'
                              : 'bg-amber-100 text-amber-800'
                          }`}>
                            {doc.verificationStatus}
                          </span>
                          {doc.verificationStatus !== 'VERIFIED' && !isExpired && (
                            <button
                              onClick={() => verifyDocMutation.mutate(doc.id)}
                              className="px-2 py-1 bg-emerald-600 hover:bg-emerald-700 text-white font-medium rounded text-[11px]"
                            >
                              Verify Doc
                            </button>
                          )}
                        </div>
                      </div>
                    );
                  })}
                </div>
              ) : (
                <div className="text-center py-6 text-slate-400 border border-dashed border-slate-200 rounded-lg text-xs">
                  No documents on file. Upload mandatory GST/PAN or ISO compliance documents.
                </div>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Onboard Supplier Modal */}
      {showCreateModal && (
        <div className="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl border border-slate-200 max-w-md w-full p-6 shadow-xl space-y-4">
            <h2 className="text-base font-bold text-slate-900">Onboard New Supplier</h2>
            <div className="space-y-3 text-xs">
              <div>
                <label className="font-semibold text-slate-700 block mb-1">Company Legal Name</label>
                <input
                  type="text"
                  value={companyName}
                  onChange={(e) => setCompanyName(e.target.value)}
                  placeholder="e.g. Cisco Systems India"
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 focus:outline-none focus:border-blue-600"
                />
              </div>
              <div>
                <label className="font-semibold text-slate-700 block mb-1">Official Email</label>
                <input
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="e.g. sales@cisco.local"
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 focus:outline-none focus:border-blue-600"
                />
              </div>
              <div>
                <label className="font-semibold text-slate-700 block mb-1">Tax ID / GST Number</label>
                <input
                  type="text"
                  value={taxId}
                  onChange={(e) => setTaxId(e.target.value)}
                  placeholder="e.g. 29AABCC1234D1Z5"
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 focus:outline-none focus:border-blue-600 font-mono"
                />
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
                onClick={() => createSupplierMutation.mutate({ companyName, email, taxId })}
                disabled={!companyName || !email || !taxId || createSupplierMutation.isPending}
                className="px-3 py-1.5 text-xs font-semibold bg-blue-600 hover:bg-blue-700 text-white rounded-lg disabled:opacity-50"
              >
                Register Supplier
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Upload Doc Modal */}
      {showDocModal && selectedSupplier && (
        <div className="fixed inset-0 z-50 bg-black/40 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl border border-slate-200 max-w-md w-full p-6 shadow-xl space-y-4">
            <h2 className="text-base font-bold text-slate-900">Upload Supplier Compliance Document</h2>
            <div className="space-y-3 text-xs">
              <div>
                <label className="font-semibold text-slate-700 block mb-1">Document Type</label>
                <select
                  value={docType}
                  onChange={(e) => setDocType(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 focus:outline-none focus:border-blue-600"
                >
                  <option value="GST_CERTIFICATE">GST Certificate</option>
                  <option value="PAN_CARD">PAN Card</option>
                  <option value="ISO_CERTIFICATE">ISO 9001 Certificate</option>
                  <option value="TAX_CLEARANCE">Tax Clearance Certificate</option>
                </select>
              </div>
              <div>
                <label className="font-semibold text-slate-700 block mb-1">Storage Key / File Reference</label>
                <input
                  type="text"
                  value={docStorageKey}
                  onChange={(e) => setDocStorageKey(e.target.value)}
                  placeholder="e.g. docs/suppliers/gst_cert_2026.pdf"
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 focus:outline-none focus:border-blue-600 font-mono"
                />
              </div>
              <div>
                <label className="font-semibold text-slate-700 block mb-1">Expiry Date (BR-31 Enforced)</label>
                <input
                  type="date"
                  value={docExpiresOn}
                  onChange={(e) => setDocExpiresOn(e.target.value)}
                  className="w-full px-3 py-2 rounded-lg border border-slate-200 focus:outline-none focus:border-blue-600"
                />
              </div>
            </div>
            <div className="flex items-center justify-end gap-2 pt-3 border-t border-slate-100">
              <button
                onClick={() => setShowDocModal(false)}
                className="px-3 py-1.5 text-xs font-semibold text-slate-600 hover:bg-slate-100 rounded-lg"
              >
                Cancel
              </button>
              <button
                onClick={() => uploadDocMutation.mutate({
                  supplierId: selectedSupplier.id,
                  type: docType,
                  storageKey: docStorageKey,
                  expiresOn: docExpiresOn,
                })}
                disabled={!docStorageKey || !docExpiresOn || uploadDocMutation.isPending}
                className="px-3 py-1.5 text-xs font-semibold bg-blue-600 hover:bg-blue-700 text-white rounded-lg disabled:opacity-50"
              >
                Upload Document
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
