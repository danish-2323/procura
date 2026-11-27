@org.springframework.modulith.ApplicationModule(
    type = org.springframework.modulith.ApplicationModule.Type.OPEN,
    allowedDependencies = {"shared", "supplier", "invoice", "user", "security", "config", "department", "budget", "purchaseorder", "requisition"}
)
package com.procura.payment;
