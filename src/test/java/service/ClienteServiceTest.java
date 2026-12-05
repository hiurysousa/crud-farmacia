package service;

import dao.ClienteDAO;
import exception.RegraNegocioException;
import exception.ValidacaoException;
import model.Cliente;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClienteServiceTest {

    private static final String CPF_VALIDO_1 = "52998224725";
    private static final String CPF_VALIDO_2 = "15350946056";
    private static final String CPF_INVALIDO = "12345678900";

    @Mock
    private ClienteDAO clienteDAO;

    @InjectMocks
    private ClienteService clienteService;

    @Test
    void deveCadastrarClienteComSucessoENormalizarDados() {
        Cliente cliente = new Cliente("  Maria Silva  ", "529.982.247-25");
        cliente.setTelefone("  85999990000  ");
        cliente.setEndereco("   ");
        cliente.setFidelidadePontos(10);

        when(clienteDAO.buscarPorCpf(CPF_VALIDO_1)).thenReturn(Optional.empty());

        clienteService.cadastrar(cliente);

        assertEquals("Maria Silva", cliente.getNome());
        assertEquals(CPF_VALIDO_1, cliente.getCpf());
        assertEquals("85999990000", cliente.getTelefone());
        assertNull(cliente.getEndereco());
        verify(clienteDAO).inserir(cliente);
    }

    @Test
    void deveFalharAoCadastrarClienteNuloOuSemNome() {
        assertThrows(ValidacaoException.class, () -> clienteService.cadastrar(null));

        Cliente semNome = new Cliente("   ", CPF_VALIDO_1);
        assertThrows(ValidacaoException.class, () -> clienteService.cadastrar(semNome));
        verify(clienteDAO, never()).inserir(any());
    }

    @Test
    void deveFalharAoCadastrarComCpfInvalido() {
        Cliente cliente = new Cliente("João", CPF_INVALIDO);

        assertThrows(ValidacaoException.class, () -> clienteService.cadastrar(cliente));
        verify(clienteDAO, never()).inserir(any());
    }

    @Test
    void deveFalharAoCadastrarComPontosNegativos() {
        Cliente cliente = new Cliente("João", CPF_VALIDO_1);
        cliente.setFidelidadePontos(-1);

        assertThrows(ValidacaoException.class, () -> clienteService.cadastrar(cliente));
        verify(clienteDAO, never()).inserir(any());
    }

    @Test
    void deveFalharAoCadastrarComCpfDuplicado() {
        Cliente cliente = new Cliente("João", CPF_VALIDO_1);
        when(clienteDAO.buscarPorCpf(CPF_VALIDO_1)).thenReturn(Optional.of(new Cliente("Outro", CPF_VALIDO_1)));

        assertThrows(RegraNegocioException.class, () -> clienteService.cadastrar(cliente));
        verify(clienteDAO, never()).inserir(any());
    }

    @Test
    void deveAtualizarClienteComSucesso() {
        Cliente existente = new Cliente("Maria Antiga", CPF_VALIDO_1);
        existente.setId(1L);

        Cliente atualizado = new Cliente(" Maria Nova ", "153.509.460-56");
        atualizado.setId(1L);
        atualizado.setFidelidadePontos(20);

        when(clienteDAO.buscarPorId(1L)).thenReturn(Optional.of(existente));
        when(clienteDAO.buscarPorCpf(CPF_VALIDO_2)).thenReturn(Optional.empty());

        clienteService.atualizar(atualizado);

        assertEquals("Maria Nova", atualizado.getNome());
        assertEquals(CPF_VALIDO_2, atualizado.getCpf());
        verify(clienteDAO).atualizar(atualizado);
    }

    @Test
    void deveFalharAoAtualizarClienteParaCpfComDigitoVerificadorInvalido() {
        Cliente atualizado = new Cliente("Maria", CPF_INVALIDO);
        atualizado.setId(1L);

        assertThrows(ValidacaoException.class, () -> clienteService.atualizar(atualizado));
        verify(clienteDAO, never()).atualizar(any());
    }

    @Test
    void deveFalharAoAtualizarClienteQuandoCpfJaPertenceAOutro() {
        Cliente existente = new Cliente("Maria", CPF_VALIDO_1);
        existente.setId(1L);

        Cliente outro = new Cliente("Carlos", CPF_VALIDO_2);
        outro.setId(2L);

        Cliente atualizado = new Cliente("Maria", CPF_VALIDO_2);
        atualizado.setId(1L);

        when(clienteDAO.buscarPorId(1L)).thenReturn(Optional.of(existente));
        when(clienteDAO.buscarPorCpf(CPF_VALIDO_2)).thenReturn(Optional.of(outro));

        assertThrows(RegraNegocioException.class, () -> clienteService.atualizar(atualizado));
        verify(clienteDAO, never()).atualizar(any());
    }

    @Test
    void deveFalharAoAtualizarSemIdOuComPontosNegativos() {
        Cliente semId = new Cliente("Maria", CPF_VALIDO_1);
        assertThrows(ValidacaoException.class, () -> clienteService.atualizar(semId));

        Cliente existente = new Cliente("Maria", CPF_VALIDO_1);
        existente.setId(1L);
        Cliente pontosNeg = new Cliente("Maria", CPF_VALIDO_1);
        pontosNeg.setId(1L);
        pontosNeg.setFidelidadePontos(-5);
        when(clienteDAO.buscarPorId(1L)).thenReturn(Optional.of(existente));

        assertThrows(ValidacaoException.class, () -> clienteService.atualizar(pontosNeg));
        verify(clienteDAO, never()).atualizar(any());
    }

    @Test
    void deveDesativarClienteAtivoEFalharSeJaDesativado() {
        Cliente ativo = new Cliente("Maria", CPF_VALIDO_1);
        ativo.setId(1L);
        ativo.setAtivo(true);

        when(clienteDAO.buscarPorId(1L)).thenReturn(Optional.of(ativo));
        clienteService.desativar(1L);
        verify(clienteDAO).desativar(1L);

        Cliente inativo = new Cliente("José", CPF_VALIDO_2);
        inativo.setId(2L);
        inativo.setAtivo(false);
        when(clienteDAO.buscarPorId(2L)).thenReturn(Optional.of(inativo));
        assertThrows(RegraNegocioException.class, () -> clienteService.desativar(2L));
        verify(clienteDAO, never()).desativar(2L);
    }

    @Test
    void deveBuscarPorCpfENomeCorretamente() {
        Cliente c = new Cliente("Ana", CPF_VALIDO_1);
        when(clienteDAO.buscarPorCpf(CPF_VALIDO_1)).thenReturn(Optional.of(c));
        when(clienteDAO.listarTodos()).thenReturn(List.of(c));
        when(clienteDAO.buscarPorNome("Ana")).thenReturn(List.of(c));

        assertEquals(c, clienteService.buscarPorCpf("529.982.247-25"));
        assertThrows(ValidacaoException.class, () -> clienteService.buscarPorCpf(CPF_INVALIDO));
        assertEquals(1, clienteService.buscarPorNome("   ").size());
        assertEquals(1, clienteService.buscarPorNome(" Ana ").size());
    }

    @Test
    void deveAdicionarEDebitarPontosComValidacoes() {
        Cliente cliente = new Cliente("Ana", CPF_VALIDO_1);
        cliente.setId(1L);
        cliente.setFidelidadePontos(10);

        when(clienteDAO.buscarPorId(1L)).thenReturn(Optional.of(cliente));

        clienteService.adicionarPontos(1L, 15);
        assertEquals(25, cliente.getFidelidadePontos());

        clienteService.debitarPontos(1L, 5);
        assertEquals(20, cliente.getFidelidadePontos());

        assertThrows(ValidacaoException.class, () -> clienteService.adicionarPontos(1L, 0));
        assertThrows(ValidacaoException.class, () -> clienteService.debitarPontos(1L, -2));
        assertThrows(RegraNegocioException.class, () -> clienteService.debitarPontos(1L, 50));

        cliente.setAtivo(false);
        assertThrows(RegraNegocioException.class, () -> clienteService.adicionarPontos(1L, 5));
        assertThrows(RegraNegocioException.class, () -> clienteService.debitarPontos(1L, 5));
    }
}
