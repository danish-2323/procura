@org.springframework.modulith.ApplicationModule(
    type = org.springframework.modulith.ApplicationModule.Type.OPEN,
    allowedDependencies = {"shared", "purchaseorder", "inventory", "department", "user", "security", "requisition"}
)
package com.procura.receiving;
