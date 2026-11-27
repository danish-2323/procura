package com.procura.receiving;

import com.procura.catalog.domain.Category;
import com.procura.catalog.repo.CategoryRepository;
import com.procura.department.domain.Department;
import com.procura.department.domain.Warehouse;
import com.procura.department.repo.DepartmentRepository;
import com.procura.department.repo.WarehouseRepository;
import com.procura.purchaseorder.domain.PurchaseOrder;
import com.procura.purchaseorder.domain.PurchaseOrderItem;
import com.procura.purchaseorder.domain.PurchaseOrderStatus;
import com.procura.purchaseorder.repo.PurchaseOrderRepository;
import com.procura.receiving.dto.CreateGoodsReceiptRequest;
import com.procura.receiving.dto.GoodsReceiptDto;
import com.procura.receiving.service.ReceivingService;
import com.procura.requisition.domain.Requisition;
import com.procura.requisition.domain.RequisitionItem;
import com.procura.requisition.domain.RequisitionStatus;
import com.procura.requisition.repo.RequisitionRepository;
import com.procura.security.CurrentUser;
import com.procura.shared.exception.BusinessRuleException;
import com.procura.supplier.domain.Supplier;
import com.procura.supplier.domain.SupplierStatus;
import com.procura.supplier.repo.SupplierRepository;
import com.procura.user.domain.Role;
import com.procura.user.domain.User;
import com.procura.user.repo.RoleRepository;
import com.procura.user.repo.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class GoodsReceiptTest {

    @Autowired
    private ReceivingService receivingService;

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private RequisitionRepository requisitionRepository;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private WarehouseRepository warehouseRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    private CurrentUser warehouseUser;
    private PurchaseOrder confirmedPo;
    private PurchaseOrder draftPo;
    private PurchaseOrderItem poItem;

    @BeforeEach
    void setUp() {
        Role whRole = roleRepository.findByName("WAREHOUSE_MANAGER")
            .orElseGet(() -> roleRepository.save(new Role(null, "WAREHOUSE_MANAGER")));

        Department dept = departmentRepository.save(Department.builder()
            .name("Supply Chain " + System.currentTimeMillis())
            .budgetTotal(BigDecimal.valueOf(1000000))
            .fiscalYear("2026-2027")
            .currency("INR")
            .build());

        User user = userRepository.save(User.builder()
            .email("wh.manager." + System.currentTimeMillis() + "@procura.local")
            .passwordHash("$2a$10$dummyHashPass1234567890")
            .fullName("WH Manager")
            .role(whRole)
            .department(dept)
            .build());

        warehouseUser = CurrentUser.builder()
            .id(user.getId())
            .email(user.getEmail())
            .role("WAREHOUSE_MANAGER")
            .departmentId(dept.getId())
            .build();

        Category category = categoryRepository.findByName("IT & Hardware")
            .orElseGet(() -> categoryRepository.save(Category.builder()
                .name("IT & Hardware")
                .description("Tech items")
                .build()));

        Supplier supplier = supplierRepository.save(Supplier.builder()
            .companyName("Logitech Direct " + System.currentTimeMillis())
            .email("logi." + System.currentTimeMillis() + "@procura.local")
            .taxId("GST" + System.currentTimeMillis())
            .verificationStatus(SupplierStatus.VERIFIED)
            .blacklisted(false)
            .build());

        Warehouse warehouse = warehouseRepository.save(Warehouse.builder()
            .code("WH-BLR-" + System.currentTimeMillis())
            .name("Bangalore Depot")
            .build());

        Requisition req = requisitionRepository.save(Requisition.builder()
            .requisitionNumber("REQ-GR-" + System.currentTimeMillis())
            .requester(user)
            .department(dept)
            .status(RequisitionStatus.APPROVED)
            .totalAmount(BigDecimal.valueOf(50000.00))
            .justification("Keyboards")
            .neededBy(LocalDate.now().plusDays(10))
            .build());

        confirmedPo = PurchaseOrder.builder()
            .poNumber("PO-GR-" + System.currentTimeMillis())
            .requisition(req)
            .supplier(supplier)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.CONFIRMED)
            .currency("INR")
            .build();

        poItem = PurchaseOrderItem.builder()
            .name("Mechanical Keyboard")
            .quantity(10) // 10 units ordered
            .unitPrice(BigDecimal.valueOf(2000.00))
            .taxRate(BigDecimal.valueOf(18.00))
            .lineTotal(BigDecimal.valueOf(23600.00))
            .build();
        confirmedPo.addItem(poItem);
        confirmedPo = purchaseOrderRepository.save(confirmedPo);

        draftPo = purchaseOrderRepository.save(PurchaseOrder.builder()
            .poNumber("PO-DRAFT-GR-" + System.currentTimeMillis())
            .requisition(req)
            .supplier(supplier)
            .shipToWarehouse(warehouse)
            .status(PurchaseOrderStatus.DRAFT)
            .currency("INR")
            .build());
    }

    @Test
    @DisplayName("Cannot receive against unconfirmed PO")
    void cannotReceiveAgainstUnconfirmedPo() {
        CreateGoodsReceiptRequest req = new CreateGoodsReceiptRequest(
            draftPo.getId(),
            null,
            List.of(new CreateGoodsReceiptRequest.CreateGoodsReceiptItemRequest(
                poItem.getId(), 5, 0, 0, "Test"
            ))
        );

        assertThatThrownBy(() -> receivingService.createGoodsReceipt(req, warehouseUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("RECEIPT_PO_NOT_CONFIRMED");
    }

    @Test
    @DisplayName("BR-13: Over-receiving beyond ordered quantity is rejected")
    void br13_receivedQuantityWithinOrdered() {
        // Ordered = 10. Attempting to receive 12 -> over-receiving rejected per BR-13
        CreateGoodsReceiptRequest req = new CreateGoodsReceiptRequest(
            confirmedPo.getId(),
            null,
            List.of(new CreateGoodsReceiptRequest.CreateGoodsReceiptItemRequest(
                poItem.getId(), 10, 2, 0, "Over-receipt attempt"
            ))
        );

        assertThatThrownBy(() -> receivingService.createGoodsReceipt(req, warehouseUser))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("BR-13");
    }

    @Test
    @DisplayName("BR-29: Receipt segregation into accepted, damaged and missing, with automatic PO status update")
    void br29_inventoryReceiptSegregationAndPoStatusUpdate() {
        // First receipt: Partial receipt (6 units: 4 accepted, 1 damaged, 1 missing)
        CreateGoodsReceiptRequest partialReq = new CreateGoodsReceiptRequest(
            confirmedPo.getId(),
            null,
            List.of(new CreateGoodsReceiptRequest.CreateGoodsReceiptItemRequest(
                poItem.getId(), 4, 1, 1, "Partial delivery"
            ))
        );

        GoodsReceiptDto partialGr = receivingService.createGoodsReceipt(partialReq, warehouseUser);
        assertThat(partialGr.items()).hasSize(1);
        assertThat(partialGr.items().get(0).acceptedQty()).isEqualTo(4);
        assertThat(partialGr.items().get(0).damagedQty()).isEqualTo(1);
        assertThat(partialGr.items().get(0).missingQty()).isEqualTo(1);

        PurchaseOrder updatedPo = purchaseOrderRepository.findById(confirmedPo.getId()).orElseThrow();
        assertThat(updatedPo.getStatus()).isEqualTo(PurchaseOrderStatus.PARTIALLY_RECEIVED);

        // Second receipt: Remaining 4 units (4 accepted) -> PO becomes FULLY_RECEIVED
        CreateGoodsReceiptRequest fullReq = new CreateGoodsReceiptRequest(
            confirmedPo.getId(),
            null,
            List.of(new CreateGoodsReceiptRequest.CreateGoodsReceiptItemRequest(
                poItem.getId(), 4, 0, 0, "Final delivery"
            ))
        );

        receivingService.createGoodsReceipt(fullReq, warehouseUser);
        PurchaseOrder fullyReceivedPo = purchaseOrderRepository.findById(confirmedPo.getId()).orElseThrow();
        assertThat(fullyReceivedPo.getStatus()).isEqualTo(PurchaseOrderStatus.FULLY_RECEIVED);
    }
}
