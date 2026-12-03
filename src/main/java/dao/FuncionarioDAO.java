package dao;

import model.Farmaceutico;
import model.Funcionario;

import java.util.List;
import java.util.Optional;

public interface FuncionarioDAO {

    // Persiste em pessoa, funcionario e (se Farmaceutico) farmaceutico
    void inserir(Funcionario funcionario);

    void atualizar(Funcionario funcionario);

    // Desativação lógica (ativo = false) para preservar histórico
    void desativar(Long id);

    // Retorna instância concreta de Farmaceutico quando aplicável
    Optional<Funcionario> buscarPorId(Long id);

    Optional<Funcionario> buscarPorCpf(String cpf);

    Optional<Funcionario> buscarPorMatricula(String matricula);

    Optional<Farmaceutico> buscarPorCrf(String crf);

    List<Funcionario> listarTodos();

    List<Farmaceutico> listarFarmaceuticosAtivos();
}
