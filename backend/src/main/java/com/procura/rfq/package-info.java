@org.springframework.modulith.ApplicationModule(
    type = org.springframework.modulith.ApplicationModule.Type.OPEN,
    allowedDependencies = {"shared", "requisition", "supplier", "user", "security", "catalog"}
)
package com.procura.rfq;
