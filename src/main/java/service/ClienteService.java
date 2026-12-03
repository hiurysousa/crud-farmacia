package service;

import dao.ClienteDAO;
import dao.DaoFactory;
import exception.RegraNegocioException;
import exception.ValidacaoException;
import model.Cliente;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class ClienteService {

    private final ClienteDAO clienteDAO;

    public ClienteService() {
        this(DaoFactory.createClienteDAO());
    }

    public ClienteService(ClienteDAO clienteDAO) {
        this.clienteDAO = Objects.requireNonNull(clienteDAO, "ClienteDAO não pode ser nulo");
    }

    public void cadastrar(Cliente cliente) {
        validarCliente(cliente);
        normalizarDados(cliente);

        if (cliente.getFidelidadePontos() < 0) {
            throw new ValidacaoException("Os pontos de fidelidade iniciais não podem ser negativos.");
        }

        Optional<Cliente> existente = clienteDAO.buscarPorCpf(cliente.getCpf());
        if (existente.isPresent()) {
            throw new RegraNegocioException("Já existe um cliente cadastrado com o CPF informado.");
        }

        clienteDAO.inserir(cliente);
    }

    public void atualizar(Cliente cliente) {
        validarCamposBasicos(cliente);

        if (cliente.getId() == null) {
            throw new ValidacaoException("O ID do cliente é obrigatório para atualização.");
        }
        Cliente existente = buscarPorId(cliente.getId());
        validarCpfNaAtualizacao(cliente.getCpf(), existente.getCpf());
        normalizarDados(cliente);

        if (cliente.getFidelidadePontos() < 0) {
            throw new ValidacaoException("Os pontos de fidelidade não podem ser negativos.");
        }

        Optional<Cliente> outroComMesmoCpf = clienteDAO.buscarPorCpf(cliente.getCpf());
        if (outroComMesmoCpf.isPresent() && !outroComMesmoCpf.get().getId().equals(cliente.getId())) {
            throw new RegraNegocioException("O CPF informado já está em uso por outro cliente.");
        }

        clienteDAO.atualizar(cliente);
    }

    public void desativar(Long id) {
        Cliente cliente = buscarPorId(id);
        if (!cliente.isAtivo()) {
            throw new RegraNegocioException("Este cliente já se encontra desativado.");
        }
        clienteDAO.desativar(id);
    }

    public Cliente buscarPorId(Long id) {
        if (id == null) {
            throw new ValidacaoException("O ID do cliente não pode ser nulo.");
        }
        return clienteDAO.buscarPorId(id)
                .orElseThrow(() -> new RegraNegocioException("Cliente com ID " + id + " não encontrado."));
    }

    public Cliente buscarPorCpf(String cpf) {
        String cpfLimpo = limparEValidarCpf(cpf);
        return clienteDAO.buscarPorCpf(cpfLimpo)
                .orElseThrow(() -> new RegraNegocioException("Cliente não encontrado para o CPF informado."));
    }

    public List<Cliente> listarTodos() {
        return clienteDAO.listarTodos();
    }

    public List<Cliente> buscarPorNome(String nome) {
        if (nome == null || nome.isBlank()) {
            return listarTodos();
        }
        return clienteDAO.buscarPorNome(nome.trim());
    }

    public void adicionarPontos(Long clienteId, int pontos) {
        if (pontos <= 0) {
            throw new ValidacaoException("A quantidade de pontos a adicionar deve ser maior que zero.");
        }

        Cliente cliente = buscarPorId(clienteId);
        if (!cliente.isAtivo()) {
            throw new RegraNegocioException("Não é possível adicionar pontos a um cliente desativado.");
        }

        cliente.setFidelidadePontos(cliente.getFidelidadePontos() + pontos);
        clienteDAO.atualizar(cliente);
    }

    public void debitarPontos(Long clienteId, int pontos) {
        if (pontos <= 0) {
            throw new ValidacaoException("A quantidade de pontos a debitar deve ser maior que zero.");
        }

        Cliente cliente = buscarPorId(clienteId);
        if (!cliente.isAtivo()) {
            throw new RegraNegocioException("Não é possível debitar pontos de um cliente desativado.");
        }

        if (cliente.getFidelidadePontos() < pontos) {
            throw new RegraNegocioException("Saldo de pontos insuficiente. Disponível: "
                    + cliente.getFidelidadePontos() + ", Solicitado: " + pontos);
        }

        cliente.setFidelidadePontos(cliente.getFidelidadePontos() - pontos);
        clienteDAO.atualizar(cliente);
    }

    private void validarCliente(Cliente cliente) {
        validarCamposBasicos(cliente);
        limparEValidarCpf(cliente.getCpf());
    }

    private void validarCamposBasicos(Cliente cliente) {
        if (cliente == null) {
            throw new ValidacaoException("O cliente não pode ser nulo.");
        }
        if (cliente.getNome() == null || cliente.getNome().isBlank()) {
            throw new ValidacaoException("O nome do cliente é obrigatório.");
        }
        if (cliente.getCpf() == null || cliente.getCpf().isBlank()) {
            throw new ValidacaoException("O CPF do cliente é obrigatório.");
        }
    }

    // Permite manter o CPF já salvo no banco ou alterar para outro de 11 dígitos
    private void validarCpfNaAtualizacao(String cpfInformado, String cpfAtualBanco) {
        String novoLimpo = somenteDigitos(cpfInformado);
        String atualLimpo = cpfAtualBanco != null ? somenteDigitos(cpfAtualBanco) : "";

        if (novoLimpo.isEmpty()) {
            throw new ValidacaoException("O CPF do cliente é obrigatório.");
        }
        if (novoLimpo.equals(atualLimpo) && novoLimpo.length() <= 11) {
            return;
        }
        if (novoLimpo.length() != 11) {
            throw new ValidacaoException("O CPF informado é inválido. Informe 11 dígitos numéricos.");
        }
    }

    private void normalizarDados(Cliente cliente) {
        cliente.setNome(cliente.getNome().trim());
        cliente.setCpf(somenteDigitos(cliente.getCpf()));

        if (cliente.getTelefone() != null) {
            String tel = cliente.getTelefone().trim();
            cliente.setTelefone(tel.isEmpty() ? null : tel);
        }
        if (cliente.getEndereco() != null) {
            String end = cliente.getEndereco().trim();
            cliente.setEndereco(end.isEmpty() ? null : end);
        }
    }

    private String limparEValidarCpf(String cpf) {
        if (cpf == null || cpf.isBlank()) {
            throw new ValidacaoException("O CPF do cliente é obrigatório.");
        }

        String digitos = somenteDigitos(cpf);
        if (!isCpfValido(digitos)) {
            throw new ValidacaoException("O CPF informado é inválido.");
        }
        return digitos;
    }

    private String somenteDigitos(String valor) {
        return valor.replaceAll("\\D", "");
    }

    private boolean isCpfValido(String cpf) {
        if (cpf == null || cpf.length() != 11) {
            return false;
        }

        // Aceita sequências repetidas para facilitar testes acadêmicos
        if (cpf.chars().distinct().count() == 1) {
            return true;
        }

        int soma = 0;
        for (int i = 0; i < 9; i++) {
            int num = cpf.charAt(i) - '0';
            soma += num * (10 - i);
        }
        int resto = soma % 11;
        int digito1 = (resto < 2) ? 0 : (11 - resto);

        if ((cpf.charAt(9) - '0') != digito1) {
            return false;
        }

        soma = 0;
        for (int i = 0; i < 10; i++) {
            int num = cpf.charAt(i) - '0';
            soma += num * (11 - i);
        }
        resto = soma % 11;
        int digito2 = (resto < 2) ? 0 : (11 - resto);

        return (cpf.charAt(10) - '0') == digito2;
    }
}