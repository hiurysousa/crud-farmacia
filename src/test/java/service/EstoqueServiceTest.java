package service;

import dao.LoteEstoqueDAO;
import dao.ProdutoDAO;
import exception.RegraNegocioException;
import exception.ValidacaoException;
import model.Cosmetico;
import model.LoteEstoque;
import model.Produto;
import model.enums.CategoriaUsoCosmetico;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EstoqueServiceTest {

    @Mock
    private LoteEstoqueDAO loteDAO;

    @Mock
    private ProdutoDAO produtoDAO;

    @InjectMocks
    private EstoqueService estoqueService;

    private Produto criarProdutoAtivo(Long id) {
        Cosmetico c = new Cosmetico("Shampoo", "Marca", new BigDecimal("25.00"), "7890001");
        c.setId(id);
        c.setCategoriaUso(CategoriaUsoCosmetico.CABELO);
        c.setAtivo(true);
        return c;
    }

    @Test
    void deveDarEntradaEmLoteValidoENormalizarNumero() {
        Produto prod = criarProdutoAtivo(1L);
        LoteEstoque lote = new LoteEstoque(prod, "  L001  ", LocalDate.now().plusMonths(6), 20);

        when(produtoDAO.buscarPorId(1L)).thenReturn(Optional.of(prod));
        when(loteDAO.buscarPorProdutoENumero(1L, "L001")).thenReturn(Optional.empty());

        estoqueService.darEntradaLote(lote);

        assertEquals("L001", lote.getNumeroLote());
        verify(loteDAO).inserir(lote);
    }

    @Test
    void deveFalharAoDarEntradaComProdutoDesativadoLoteInativoOuValidadeExpirada() {
        Produto prodAtivo = criarProdutoAtivo(1L);

        LoteEstoque vencido = new LoteEstoque(prodAtivo, "L001", LocalDate.now().minusDays(1), 10);
        assertThrows(RegraNegocioException.class, () -> estoqueService.darEntradaLote(vencido));

        LoteEstoque loteInativo = new LoteEstoque(prodAtivo, "L002", LocalDate.now().plusDays(10), 10);
        loteInativo.setAtivo(false);
        assertThrows(RegraNegocioException.class, () -> estoqueService.darEntradaLote(loteInativo));

        Produto prodInativo = criarProdutoAtivo(2L);
        prodInativo.setAtivo(false);
        LoteEstoque loteProdInativo = new LoteEstoque(prodInativo, "L003", LocalDate.now().plusDays(10), 10);
        when(produtoDAO.buscarPorId(2L)).thenReturn(Optional.of(prodInativo));
        assertThrows(RegraNegocioException.class, () -> estoqueService.darEntradaLote(loteProdInativo));

        LoteEstoque duplicado = new LoteEstoque(prodAtivo, "L004", LocalDate.now().plusDays(10), 10);
        when(produtoDAO.buscarPorId(1L)).thenReturn(Optional.of(prodAtivo));
        when(loteDAO.buscarPorProdutoENumero(1L, "L004")).thenReturn(Optional.of(duplicado));
        assertThrows(RegraNegocioException.class, () -> estoqueService.darEntradaLote(duplicado));

        verify(loteDAO, never()).inserir(any());
    }

    @Test
    void deveAtualizarLoteComSucessoEImpedirTrocaDeProdutoOuReativacaoDeVencido() {
        Produto prod1 = criarProdutoAtivo(1L);
        Produto prod2 = criarProdutoAtivo(2L);

        LocalDate validadeFutura = LocalDate.now().plusMonths(3);
        LoteEstoque existente = new LoteEstoque(prod1, "L001", validadeFutura, 15);
        existente.setId(10L);

        LoteEstoque atualizado = new LoteEstoque(prod1, " L001 ", validadeFutura, 25);
        atualizado.setId(10L);

        when(loteDAO.buscarPorId(10L)).thenReturn(Optional.of(existente));
        when(produtoDAO.buscarPorId(1L)).thenReturn(Optional.of(prod1));
        when(loteDAO.buscarPorProdutoENumero(1L, "L001")).thenReturn(Optional.of(existente));

        estoqueService.atualizarLote(atualizado);
        verify(loteDAO).atualizar(atualizado);

        LoteEstoque trocaProduto = new LoteEstoque(prod2, "L001", validadeFutura, 10);
        trocaProduto.setId(10L);
        assertThrows(RegraNegocioException.class, () -> estoqueService.atualizarLote(trocaProduto));

        LoteEstoque novaValidadeExpirada = new LoteEstoque(prod1, "L001", LocalDate.now().minusDays(2), 10);
        novaValidadeExpirada.setId(10L);
        assertThrows(RegraNegocioException.class, () -> estoqueService.atualizarLote(novaValidadeExpirada));

        LoteEstoque loteJaVencido = new LoteEstoque(prod1, "L002", LocalDate.now().minusDays(5), 10);
        loteJaVencido.setId(11L);
        loteJaVencido.setAtivo(false);
        when(loteDAO.buscarPorId(11L)).thenReturn(Optional.of(loteJaVencido));

        LoteEstoque tentativaReativar = new LoteEstoque(prod1, "L002", LocalDate.now().minusDays(5), 10);
        tentativaReativar.setId(11L);
        tentativaReativar.setAtivo(true);
        assertThrows(RegraNegocioException.class, () -> estoqueService.atualizarLote(tentativaReativar));
    }

    @Test
    void deveRealizarBaixaFefoFracionadaEConsultarSaldo() {
        Produto prod = criarProdutoAtivo(1L);
        LoteEstoque lote1 = new LoteEstoque(prod, "L1", LocalDate.now().plusDays(10), 4);
        lote1.setId(1L);
        LoteEstoque lote2 = new LoteEstoque(prod, "L2", LocalDate.now().plusDays(30), 10);
        lote2.setId(2L);

        when(produtoDAO.buscarPorId(1L)).thenReturn(Optional.of(prod));
        when(loteDAO.listarDisponiveisPorProduto(1L)).thenReturn(List.of(lote1, lote2));

        assertEquals(14, estoqueService.consultarSaldoDisponivel(1L));

        List<EstoqueService.AlocacaoLote> alocacoes = estoqueService.baixarEstoqueFefo(1L, 7);

        assertEquals(2, alocacoes.size());
        assertEquals(4, alocacoes.get(0).quantidadeConsumida());
        assertEquals(0, lote1.getQuantidade());
        assertEquals(3, alocacoes.get(1).quantidadeConsumida());
        assertEquals(7, lote2.getQuantidade());
        verify(loteDAO, times(2)).atualizar(any());
    }

    @Test
    void deveFalharBaixaFefoQuandoProdutoDesativadoOuEstoqueInsuficiente() {
        Produto prodInativo = criarProdutoAtivo(1L);
        prodInativo.setAtivo(false);
        when(produtoDAO.buscarPorId(1L)).thenReturn(Optional.of(prodInativo));
        assertThrows(RegraNegocioException.class, () -> estoqueService.baixarEstoqueFefo(1L, 2));

        Produto prodAtivo = criarProdutoAtivo(2L);
        LoteEstoque lote = new LoteEstoque(prodAtivo, "L1", LocalDate.now().plusDays(10), 3);
        when(produtoDAO.buscarPorId(2L)).thenReturn(Optional.of(prodAtivo));
        when(loteDAO.listarDisponiveisPorProduto(2L)).thenReturn(List.of(lote));
        assertThrows(RegraNegocioException.class, () -> estoqueService.baixarEstoqueFefo(2L, 5));
        assertThrows(ValidacaoException.class, () -> estoqueService.baixarEstoqueFefo(2L, 0));
    }

    @Test
    void deveEstornarEstoqueEDesativarLoteComValidacoes() {
        Produto prod = criarProdutoAtivo(1L);
        LoteEstoque lote = new LoteEstoque(prod, "L1", LocalDate.now().plusDays(10), 5);
        lote.setId(1L);

        when(loteDAO.buscarPorId(1L)).thenReturn(Optional.of(lote));
        estoqueService.estornarEstoque(1L, 3);
        assertEquals(8, lote.getQuantidade());
        verify(loteDAO).atualizar(lote);

        lote.setQuantidade(Integer.MAX_VALUE - 1);
        assertThrows(RegraNegocioException.class, () -> estoqueService.estornarEstoque(1L, 5));
        assertThrows(ValidacaoException.class, () -> estoqueService.estornarEstoque(1L, 0));

        estoqueService.desativarLote(1L);
        verify(loteDAO).desativar(1L);
        lote.setAtivo(false);
        assertThrows(RegraNegocioException.class, () -> estoqueService.desativarLote(1L));
    }
}
