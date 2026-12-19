package de.stevee.greggame.domain.machine;

public enum NanochipModule {
    BOARD("Full-Board Immersion Device", null, Packet.BOARD, 0, 1),
    PART("Part Processing Apparatus", null, Packet.PART, 0, 6),
    ETCH("Ultra-high Energy Etching Array", Packet.BOARD, Packet.ETCHED, 1, 2),
    CUT("Nanoprecision Cutting Chamber", Packet.ETCHED, Packet.DIE, 2, 3),
    TRACE("Nanoprecision Wire Tracer", null, Packet.TRACE, 0, 6),
    STRAND("Superconductive Strand Splitter", null, Packet.STRAND, 0, 6),
    SPLITTER("Nanopart Splitter", null, null, 3, 6),
    OPTICAL("Optically Optimized Organizer", Packet.DIE, Packet.OPTICAL, 3, 6),
    WRAP("Nanometer Encasement Wrapper", Packet.DIE, Packet.ENCASED, 3, 6),
    BIO("Accelerated Biological Coordinator", Packet.DIE, Packet.BIO, 3, 6),
    MATRIX("Nanochip Assembly Matrix", null, null, 6, 0);

    public enum Packet { BOARD, PART, ETCHED, DIE, TRACE, STRAND, OPTICAL, ENCASED, BIO }

    private final String title;
    private final Packet input;
    private final Packet output;
    private final int inputChannel;
    private final int outputChannel;

    NanochipModule(String title, Packet input, Packet output, int inputChannel, int outputChannel) {
        this.title = title;
        this.input = input;
        this.output = output;
        this.inputChannel = inputChannel;
        this.outputChannel = outputChannel;
    }

    public String title() { return title; }
    public Packet input() { return input; }
    public Packet output() { return output; }
    public int inputChannel() { return inputChannel; }
    public int outputChannel() { return outputChannel; }
}
