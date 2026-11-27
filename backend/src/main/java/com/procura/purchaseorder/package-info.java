@org.springframework.modulith.ApplicationModule(
    type = org.springframework.modulith.ApplicationModule.Type.OPEN,
    allowedDependencies = {"shared", "requisition", "rfq", "supplier", "budget", "department", "user", "security", "config"}
)
package com.procura.purchaseorder;
