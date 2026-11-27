@org.springframework.modulith.ApplicationModule(
    type = org.springframework.modulith.ApplicationModule.Type.OPEN,
    allowedDependencies = {"shared", "user", "department", "catalog", "budget", "approval", "security"}
)
package com.procura.requisition;
