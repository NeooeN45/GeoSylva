package com.forestry.counter.presentation.screens.field

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.forestry.counter.domain.field.*
import com.forestry.counter.domain.repository.*
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class WorksitesState(val sites: List<SavedWorksite> = emptyList(),val detail: SavedWorksite?=null,
    val form: WorksiteForm?=null,val parcels: List<WorksiteParcel> = emptyList(),val choices: List<FieldTargetChoice> = emptyList(),
    val sheet: DispatchSheet? = null,
    val linked: List<FieldTargetChoice> = emptyList(),val busy: Boolean=true,val error: FieldError?=null,val accessLost: Boolean=false)
class WorksitesViewModel(private val repository: FieldRepository): ViewModel() {
    private val mutable=MutableStateFlow(WorksitesState())
    val state=mutable.asStateFlow()
    private var access: FieldAccess?=null
    private var newId: String?=null
    init {
        action {access=repository.captureAccess();refresh()}
        viewModelScope.launch {repository.accessChanges().collect {
            if(access!=null && !repository.isCurrent(checkNotNull(access))) mutable.value=WorksitesState(busy=false,accessLost=true,error=FieldError.ACCESS_CHANGED)
        }}
    }
    private suspend fun refresh() {mutable.value=mutable.value.copy(sites=repository.sites(checkNotNull(access)))}
    fun reload() {if(!ready() || mutable.value.form!=null) return;action {
        refresh()
        val id=mutable.value.detail?.id
        if(id!=null) {
            val current=mutable.value.sites.firstOrNull {it.id==id} ?: throw FieldException(FieldError.UNAVAILABLE)
            showSite(current)
        }
    }}
    fun create() {if(!ready()) return;newId=UUID.randomUUID().toString();action {
        mutable.value=mutable.value.copy(detail=null,form=WorksiteForm(),parcels=repository.parcelChoices(checkNotNull(access)))
    }}
    fun edit() {if(!ready()) return;action {mutable.value=mutable.value.copy(form=mutable.value.detail?.form,parcels=repository.parcelChoices(checkNotNull(access)))}}
    fun change(form: WorksiteForm) {if(ready()) mutable.value=mutable.value.copy(form=form,error=null)}
    fun open(site: SavedWorksite) {if(!ready()) return;action {
        showSite(site)
    }}
    fun close() {if(ready()) {mutable.value=mutable.value.copy(detail=null,form=null,sheet=null,error=null);action {refresh()}}}
    fun save() {if(!ready()) return
        val form=mutable.value.form ?: return
        if (form.name.isBlank()) {
            mutable.value=mutable.value.copy(error=FieldError.INVALID)
            return
        }
        action {
            val old=mutable.value.detail
            val saved=repository.saveSite(old?.id ?: checkNotNull(newId),form,old?.revision ?: 0,old?.archived ?: false,checkNotNull(access))
            showSite(saved)
            refresh()
        }
    }
    fun archive() {if(!ready()) return;val site=mutable.value.detail ?: return
        action {
            repository.saveSite(site.id,site.form,site.revision,!site.archived,checkNotNull(access))
            mutable.value=mutable.value.copy(detail=null,form=null,sheet=null);refresh()
        }
    }
    fun link(choice: FieldTargetChoice) {if(!ready()) return;val site=mutable.value.detail ?: return
        action {repository.link(site.id,choice.target,checkNotNull(access));mutable.value=mutable.value.copy(linked=repository.linked(site.id,checkNotNull(access)))}
    }
    private suspend fun showSite(site: SavedWorksite) {
        val key = checkNotNull(access)
        val linked = repository.linked(site.id, key)
        val choices = repository.woodChoices(key)
        val current = mutable.value.copy(detail = site, form = null, linked = linked, choices = choices, sheet = null)
        val sheet = try {
            repository.dispatch(site, key)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            if (repository.isCurrent(key)) mutable.value = current
            throw e
        }
        if (!repository.isCurrent(key)) throw FieldException(FieldError.ACCESS_CHANGED)
        mutable.value = current.copy(sheet = sheet)
    }
    fun classify(revision: Long, assignments: List<LineAssignment>) {
        val site = mutable.value.detail ?: return
        if (!ready() || site.archived || revision != mutable.value.sheet?.revision) return
        action {
            val key = checkNotNull(access)
            val sheet = repository.classifyDispatch(site, revision, assignments, key)
            if (!repository.isCurrent(key)) throw FieldException(FieldError.ACCESS_CHANGED)
            mutable.value = mutable.value.copy(sheet = sheet)
        }
    }
    private fun ready()=!mutable.value.busy && !mutable.value.accessLost
    private fun action(block:suspend ()->Unit) {
        mutable.value=mutable.value.copy(busy=true,error=null)
        viewModelScope.launch {
            try {block()}
            catch(e:CancellationException) {throw e}
            catch(e:Exception) {
                if(access!=null && !repository.isCurrent(checkNotNull(access))) mutable.value=WorksitesState(accessLost=true,error=FieldError.ACCESS_CHANGED)
                else mutable.value=mutable.value.copy(error=(e as? FieldException)?.code ?: if(e is IllegalArgumentException) FieldError.INVALID else FieldError.IO)
            } finally {
                if(access!=null && !repository.isCurrent(checkNotNull(access))) mutable.value=WorksitesState(busy=false,accessLost=true,error=FieldError.ACCESS_CHANGED)
                else mutable.value=mutable.value.copy(busy=false)
            }
        }
    }
}
