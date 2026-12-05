package service;

import dao.FuncionarioDAO;
import exception.RegraNegocioException;
import exception.ValidacaoException;
import model.Farmaceutico;
import model.Funcionario;
import model.enums.CargoFuncionario;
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
class FuncionarioServiceTest {

    private static final String CPF_VALIDO_1 = "52998224725";
    private static final String CPF_VALIDO_2 = "15350946056";
    private static final String CPF_INVALIDO = "12345678900";

    @Mock
    private FuncionarioDAO funcionarioDAO;

    @InjectMocks
    private FuncionarioService funcionarioService;

    @Test
    void deveCadastrarAtendenteEFarmaceuticoComNormalizacao() {
        Funcionario atendente = new Funcionario("  Carlos  ", "529.982.247-25");
        atendente.setMatricula("  atd-01 ");
        atendente.setCargo(CargoFuncionario.ATENDENTE);
        atendente.setTelefone("   ");

        when(funcionarioDAO.buscarPorCpf(CPF_VALIDO_1)).thenReturn(Optional.empty());
        when(funcionarioDAO.buscarPorMatricula("ATD-01")).thenReturn(Optional.empty());

        funcionarioService.cadastrar(atendente);

        assertEquals("Carlos", atendente.getNome());
        assertEquals(CPF_VALIDO_1, atendente.getCpf());
        assertEquals("ATD-01", atendente.getMatricula());
        assertNull(atendente.getTelefone());
        verify(funcionarioDAO).inserir(atendente);

        Farmaceutico farm = new Farmaceutico("Dra. Ana", CPF_VALIDO_2, " ce-12345 ");
        farm.setMatricula("frm-01");
        when(funcionarioDAO.buscarPorCpf(CPF_VALIDO_2)).thenReturn(Optional.empty());
        when(funcionarioDAO.buscarPorMatricula("FRM-01")).thenReturn(Optional.empty());
        when(funcionarioDAO.buscarPorCrf("CE-12345")).thenReturn(Optional.empty());

        funcionarioService.cadastrar(farm);

        assertEquals("CE-12345", farm.getCrf());
        verify(funcionarioDAO).inserir(farm);
    }

    @Test
    void deveFalharAoCadastrarComInconsistenciaDeCargoOuCrfInvalido() {
        Funcionario cargoFarmSemClasse = new Funcionario("João", CPF_VALIDO_1);
        cargoFarmSemClasse.setMatricula("MAT-1");
        cargoFarmSemClasse.setCargo(CargoFuncionario.FARMACEUTICO);
        assertThrows(RegraNegocioException.class, () -> funcionarioService.cadastrar(cargoFarmSemClasse));

        Farmaceutico farmComCargoAtendente = new Farmaceutico("Ana", CPF_VALIDO_1, "CE-12345");
        farmComCargoAtendente.setMatricula("MAT-2");
        farmComCargoAtendente.setCargo(CargoFuncionario.ATENDENTE);
        assertThrows(RegraNegocioException.class, () -> funcionarioService.cadastrar(farmComCargoAtendente));

        Farmaceutico crfInvalido = new Farmaceutico("Ana", CPF_VALIDO_1, "12345");
        crfInvalido.setMatricula("MAT-3");
        assertThrows(ValidacaoException.class, () -> funcionarioService.cadastrar(crfInvalido));

        verify(funcionarioDAO, never()).inserir(any());
    }

    @Test
    void deveFalharAoCadastrarComCpfMatriculaOuCrfDuplicados() {
        Farmaceutico farm = new Farmaceutico("Ana", CPF_VALIDO_1, "CE-12345");
        farm.setMatricula("FRM-1");

        when(funcionarioDAO.buscarPorCpf(CPF_VALIDO_1)).thenReturn(Optional.of(farm));
        assertThrows(RegraNegocioException.class, () -> funcionarioService.cadastrar(farm));

        when(funcionarioDAO.buscarPorCpf(CPF_VALIDO_1)).thenReturn(Optional.empty());
        when(funcionarioDAO.buscarPorMatricula("FRM-1")).thenReturn(Optional.of(farm));
        assertThrows(RegraNegocioException.class, () -> funcionarioService.cadastrar(farm));

        when(funcionarioDAO.buscarPorMatricula("FRM-1")).thenReturn(Optional.empty());
        when(funcionarioDAO.buscarPorCrf("CE-12345")).thenReturn(Optional.of(farm));
        assertThrows(RegraNegocioException.class, () -> funcionarioService.cadastrar(farm));
    }

    @Test
    void deveAtualizarFuncionarioComSucessoInclusivePromocaoParaFarmaceutico() {
        Funcionario existente = new Funcionario("Carlos", CPF_VALIDO_1);
        existente.setId(1L);
        existente.setMatricula("ATD-01");
        existente.setCargo(CargoFuncionario.ATENDENTE);

        Farmaceutico promovido = new Farmaceutico("Carlos Silva", CPF_VALIDO_2, "ce-9999");
        promovido.setId(1L);
        promovido.setMatricula("frm-01");

        when(funcionarioDAO.buscarPorId(1L)).thenReturn(Optional.of(existente));
        when(funcionarioDAO.buscarPorCpf(CPF_VALIDO_2)).thenReturn(Optional.empty());
        when(funcionarioDAO.buscarPorMatricula("FRM-01")).thenReturn(Optional.empty());
        when(funcionarioDAO.buscarPorCrf("CE-9999")).thenReturn(Optional.empty());

        funcionarioService.atualizar(promovido);

        assertEquals("CE-9999", promovido.getCrf());
        verify(funcionarioDAO).atualizar(promovido);
    }

    @Test
    void deveFalharAoAtualizarComCpfInvalidoOuRebaixandoFarmaceutico() {
        Funcionario cpfRuim = new Funcionario("Carlos", CPF_INVALIDO);
        cpfRuim.setId(1L);
        cpfRuim.setMatricula("ATD-01");
        cpfRuim.setCargo(CargoFuncionario.ATENDENTE);
        assertThrows(ValidacaoException.class, () -> funcionarioService.atualizar(cpfRuim));

        Farmaceutico existenteFarm = new Farmaceutico("Ana", CPF_VALIDO_1, "CE-12345");
        existenteFarm.setId(2L);
        existenteFarm.setMatricula("FRM-01");

        Funcionario rebaixado = new Funcionario("Ana", CPF_VALIDO_1);
        rebaixado.setId(2L);
        rebaixado.setMatricula("FRM-01");
        rebaixado.setCargo(CargoFuncionario.ATENDENTE);

        when(funcionarioDAO.buscarPorId(2L)).thenReturn(Optional.of(existenteFarm));
        assertThrows(RegraNegocioException.class, () -> funcionarioService.atualizar(rebaixado));
        verify(funcionarioDAO, never()).atualizar(any());
    }

    @Test
    void deveDesativarEBuscarFuncionariosCorretamente() {
        Farmaceutico farm = new Farmaceutico("Ana", CPF_VALIDO_1, "CE-12345");
        farm.setId(1L);
        farm.setMatricula("FRM-1");

        when(funcionarioDAO.buscarPorId(1L)).thenReturn(Optional.of(farm));
        funcionarioService.desativar(1L);
        verify(funcionarioDAO).desativar(1L);

        farm.setAtivo(false);
        assertThrows(RegraNegocioException.class, () -> funcionarioService.desativar(1L));

        when(funcionarioDAO.buscarPorMatricula("FRM-1")).thenReturn(Optional.of(farm));
        when(funcionarioDAO.buscarPorCrf("CE-12345")).thenReturn(Optional.of(farm));
        when(funcionarioDAO.listarTodos()).thenReturn(List.of(farm));

        assertEquals(farm, funcionarioService.buscarPorMatricula(" frm-1 "));
        assertEquals(farm, funcionarioService.buscarPorCrf(" ce-12345 "));
        assertEquals(1, funcionarioService.buscarPorNome("ana").size());
        assertThrows(ValidacaoException.class, () -> funcionarioService.buscarPorMatricula("  "));
        assertThrows(ValidacaoException.class, () -> funcionarioService.buscarPorCrf(null));
    }
}
