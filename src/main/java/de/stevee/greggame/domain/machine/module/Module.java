package de.stevee.greggame.domain.machine.module;

import de.stevee.greggame.domain.crafting.modifier.Modifier;
import lombok.Getter;

@Getter
public class Module {
    String name;
    Modifier[] modifiers;

    public Module(String name, Modifier... modifiers) {
        this.name = name;
        this.modifiers = modifiers;
    }

}
