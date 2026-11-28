@org.springframework.modulith.ApplicationModule(
    type = org.springframework.modulith.ApplicationModule.Type.OPEN,
    allowedDependencies = {"shared", "purchaseorder", "receiving", "supplier", "budget", "user", "security", "config", "department", "requisition", "ai"}
)
package com.procura.invoice;
