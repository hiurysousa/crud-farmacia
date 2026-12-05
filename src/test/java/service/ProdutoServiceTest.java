package service;

import dao.ProdutoDAO;
import exception.RegraNegocioException;
import exception.ValidacaoException;
import model.Cosmetico;
import model.Medicamento;
import model.Produto;
import model.enums.CategoriaRegulatoria;
import model.enums.CategoriaUsoCosmetico;
import model.enums.TipoMedicamento;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProdutoServiceTest {

    @Mock
    private ProdutoDAO produtoDAO;

    @InjectMocks
    private ProdutoService produtoService;

    private Medicamento criarMedicamentoValido() {
        Medicamento med = new Medicamento("  Dipirona 500mg  ", "  EMS  ", new BigDecimal("15.90"), "  789123456  ");
        med.setPrincipioAtivo("  Dipirona  ");
        med.setDosagem("  500mg  ");
        med.setTipo(TipoMedicamento.ANTIINFLAMATORIO);
        med.setCategoriaRegulatoria(CategoriaRegulatoria.LIVRE);
        med.setRegistroAnvisa("   ");
        return med;
    }

    private Cosmetico criarCosmeticoValido() {
        Cosmetico cosm = new Cosmetico("Protetor Solar", "La Roche", new BigDecimal("89.90"), "789999999");
        cosm.setCategoriaUso(CategoriaUsoCosmetico.PELE);
        cosm.setHipoalergenico(true);
        return cosm;
    }

    @Test
    void deveCadastrarMedicamentoECosmeticoComNormalizacao() {
        Medicamento med = criarMedicamentoValido();
        when(produtoDAO.buscarPorCodigoBarras("789123456")).thenReturn(Optional.empty());

        produtoService.cadastrar(med);

        assertEquals("Dipirona 500mg", med.getNome());
        assertEquals("EMS", med.getFabricante());
        assertEquals("789123456", med.getCodigoBarras());
        assertEquals("Dipirona", med.getPrincipioAtivo());
        assertEquals("500mg", med.getDosagem());
        assertNull(med.getRegistroAnvisa());
        verify(produtoDAO).inserir(med);

        Cosmetico cosm = criarCosmeticoValido();
        when(produtoDAO.buscarPorCodigoBarras("789999999")).thenReturn(Optional.empty());

        produtoService.cadastrar(cosm);
        verify(produtoDAO).inserir(cosm);
    }

    @Test
    void deveFalharAoCadastrarComDadosInvalidosOuDuplicados() {
        assertThrows(ValidacaoException.class, () -> produtoService.cadastrar(null));

        Medicamento codigoInvalido = criarMedicamentoValido();
        codigoInvalido.setCodigoBarras("ABC-123");
        assertThrows(ValidacaoException.class, () -> produtoService.cadastrar(codigoInvalido));

        Medicamento precoZero = criarMedicamentoValido();
        precoZero.setPreco(BigDecimal.ZERO);
        assertThrows(ValidacaoException.class, () -> produtoService.cadastrar(precoZero));

        Medicamento semCategoria = criarMedicamentoValido();
        semCategoria.setCategoriaRegulatoria(null);
        assertThrows(ValidacaoException.class, () -> produtoService.cadastrar(semCategoria));

        Cosmetico cosmSemCategoria = criarCosmeticoValido();
        cosmSemCategoria.setCategoriaUso(null);
        assertThrows(ValidacaoException.class, () -> produtoService.cadastrar(cosmSemCategoria));

        Medicamento duplicado = criarMedicamentoValido();
        when(produtoDAO.buscarPorCodigoBarras("789123456")).thenReturn(Optional.of(duplicado));
        assertThrows(RegraNegocioException.class, () -> produtoService.cadastrar(duplicado));

        verify(produtoDAO, never()).inserir(any());
    }

    @Test
    void deveAtualizarProdutoComSucessoEFalharSeTrocarSubtipoOuDuplicarCodigo() {
        Medicamento existente = criarMedicamentoValido();
        existente.setId(1L);

        Medicamento atualizado = criarMedicamentoValido();
        atualizado.setId(1L);
        atualizado.setRegistroAnvisa(" 1.0001.0002 ");

        when(produtoDAO.buscarPorId(1L)).thenReturn(Optional.of(existente));
        when(produtoDAO.buscarPorCodigoBarras("789123456")).thenReturn(Optional.of(existente));

        produtoService.atualizar(atualizado);

        assertEquals("1.0001.0002", atualizado.getRegistroAnvisa());
        verify(produtoDAO).atualizar(atualizado);

        Cosmetico subtipoTrocado = criarCosmeticoValido();
        subtipoTrocado.setId(1L);
        assertThrows(RegraNegocioException.class, () -> produtoService.atualizar(subtipoTrocado));

        Medicamento outroProduto = criarMedicamentoValido();
        outroProduto.setId(2L);
        when(produtoDAO.buscarPorCodigoBarras("789123456")).thenReturn(Optional.of(outroProduto));
        assertThrows(RegraNegocioException.class, () -> produtoService.atualizar(atualizado));
    }

    @Test
    void deveDesativarProdutoAtivoEFalharSeJaDesativado() {
        Medicamento ativo = criarMedicamentoValido();
        ativo.setId(1L);
        ativo.setAtivo(true);

        when(produtoDAO.buscarPorId(1L)).thenReturn(Optional.of(ativo));
        produtoService.desativar(1L);
        verify(produtoDAO).desativar(1L);

        ativo.setAtivo(false);
        assertThrows(RegraNegocioException.class, () -> produtoService.desativar(1L));
        verify(produtoDAO, times(1)).desativar(1L);
    }

    @Test
    void deveBuscarProdutosPorCodigoBarrasNomeEPrincipioAtivo() {
        Medicamento med = criarMedicamentoValido();
        when(produtoDAO.buscarPorCodigoBarras("789123456")).thenReturn(Optional.of(med));
        when(produtoDAO.listarTodos()).thenReturn(List.of(med));
        when(produtoDAO.buscarPorPrincipioAtivo("Dipirona")).thenReturn(List.of(med));

        Produto encontrado = produtoService.buscarPorCodigoBarras(" 789123456 ");
        assertEquals(med, encontrado);
        assertThrows(ValidacaoException.class, () -> produtoService.buscarPorCodigoBarras("789-ABC"));
        assertEquals(1, produtoService.buscarPorNome("  ").size());
        assertEquals(1, produtoService.buscarPorPrincipioAtivo(" Dipirona ").size());
        assertThrows(ValidacaoException.class, () -> produtoService.buscarPorPrincipioAtivo("  "));
    }
}
