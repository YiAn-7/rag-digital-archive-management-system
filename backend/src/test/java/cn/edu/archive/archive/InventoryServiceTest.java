package cn.edu.archive.archive;

import cn.edu.archive.archive.service.InventoryService;
import cn.edu.archive.auth.model.CurrentUser;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InventoryServiceTest {
    private final JdbcTemplate jdbc=mock(JdbcTemplate.class);
    private final InventoryService inventory=new InventoryService(jdbc);

    @Test
    void permitsArchiveAdministratorToRecordInventoryAndRejectsInvalidInput() {
        CurrentUser admin=new CurrentUser(103,"demo.archive",100L,List.of("ARCHIVE_ADMIN"));
        when(jdbc.queryForObject("SELECT COUNT(*) FROM archive WHERE id=?",Integer.class,7L)).thenReturn(1);
        when(jdbc.queryForObject("SELECT COUNT(*) FROM archive_version WHERE id=? AND archive_id=?",Integer.class,8L,7L)).thenReturn(1);
        when(jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class)).thenReturn(55L);
        org.assertj.core.api.Assertions.assertThat(inventory.record(7,8L,"INVENTORY","OK","checked",admin)).isEqualTo(55);
        verify(jdbc).update("INSERT INTO archive_inventory_check(archive_id,version_id,check_type,result,note,actor_id) VALUES(?,?,?,?,?,?)",
                7L,8L,"INVENTORY","OK","checked",103L);
        assertThatThrownBy(()->inventory.record(7,null,"OTHER","OK",null,admin)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->inventory.record(7,null,"INVENTORY","WRONG",null,admin)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->inventory.record(0,null,"INVENTORY","OK",null,admin)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->inventory.record(7,null,"EXCEPTION","OK","x".repeat(1001),admin)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->inventory.record(999,null,"INVENTORY","OK",null,admin)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->inventory.record(7,9L,"INVENTORY","OK",null,admin)).isInstanceOf(ResponseStatusException.class);
        when(jdbc.queryForObject("SELECT COUNT(*) FROM archive_version WHERE id=? AND archive_id=?",Integer.class,9L,7L)).thenReturn(0);
        assertThatThrownBy(()->inventory.record(7,9L,"INVENTORY","OK",null,admin)).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void deniesEmployeeAndValidatesListingPagination() {
        CurrentUser employee=new CurrentUser(101,"demo.employee",100L,List.of("EMPLOYEE"));
        assertThatThrownBy(()->inventory.record(7,null,"INVENTORY","OK",null,employee)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(()->inventory.recent(-1,10)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->inventory.recent(0,101)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->inventory.recent(0,0)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->inventory.record(7,null,"INVENTORY","OK",null,null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(()->inventory.record(7,null,"INVENTORY","OK",null,
                new CurrentUser(9,"unknown",100L,List.of()))).isInstanceOf(AccessDeniedException.class);
    }
}
