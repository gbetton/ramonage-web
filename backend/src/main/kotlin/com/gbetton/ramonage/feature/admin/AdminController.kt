package com.gbetton.ramonage.feature.admin

import com.gbetton.ramonage.api.AdminsApi
import com.gbetton.ramonage.api.model.Admin
import com.gbetton.ramonage.api.model.AdminNameChange
import com.gbetton.ramonage.api.model.NewAdmin
import com.gbetton.ramonage.feature.auth.signedInAdmin
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.ZoneOffset

@RestController
@RequestMapping("/api")
class AdminController(
    private val admins: AdminDirectory,
) : AdminsApi {
    override fun listAdmins(): ResponseEntity<List<Admin>> = ResponseEntity.ok(admins.list().map { it.toApi() })

    override fun addAdmin(newAdmin: NewAdmin): ResponseEntity<Admin> =
        ResponseEntity
            .status(HttpStatus.CREATED)
            .body(admins.add(newAdmin.email, newAdmin.name, addedBy = currentEmail()).toApi())

    override fun renameAdmin(
        email: String,
        adminNameChange: AdminNameChange,
    ): ResponseEntity<Admin> = ResponseEntity.ok(admins.rename(email, adminNameChange.name).toApi())

    override fun removeAdmin(email: String): ResponseEntity<Unit> {
        admins.remove(email, removedBy = currentEmail())
        return ResponseEntity.noContent().build()
    }

    @ExceptionHandler(InvalidAdminException::class)
    fun invalid(): ResponseEntity<Unit> = ResponseEntity.badRequest().build()

    @ExceptionHandler(AlreadyAdminException::class, ProtectedAdminException::class)
    fun conflict(): ResponseEntity<Unit> = ResponseEntity.status(HttpStatus.CONFLICT).build()

    @ExceptionHandler(UnknownAdminException::class)
    fun notFound(): ResponseEntity<Unit> = ResponseEntity.notFound().build()

    // Every request that reaches this controller is signed in, checked by SecurityConfig.
    private fun currentEmail(): String = checkNotNull(signedInAdmin()?.email)

    private fun Administrator.toApi() =
        Admin(email = email, primary = primary, name = name, addedAt = addedAt?.atOffset(ZoneOffset.UTC))
}
