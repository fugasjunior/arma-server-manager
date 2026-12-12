package cz.forgottenempire.servermanager.additionalserver;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.validation.constraints.NotEmpty;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
@Entity
class AdditionalServer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @NotEmpty
    private String name;
    @NotEmpty
    private String workingDirectory;
    @NotEmpty
    private String executable;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "additional_server_arguments", joinColumns = @JoinColumn(name = "additional_server_id"))
    @Column(name = "argument")
    @OrderColumn(name = "argument_order")
    private List<String> arguments = new ArrayList<>();
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "additional_server_ports", joinColumns = @JoinColumn(name = "additional_server_id"))
    @Column(name = "port")
    @OrderColumn(name = "port_order")
    private List<Integer> ports = new ArrayList<>();
    private String imageUrl;
    private boolean autoStart;
}
