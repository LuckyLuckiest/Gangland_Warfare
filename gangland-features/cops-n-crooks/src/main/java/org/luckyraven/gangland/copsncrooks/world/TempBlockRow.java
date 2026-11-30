package org.luckyraven.gangland.copsncrooks.world;

/**
 * One persisted temporary block ({@code cop_temp_block}): the original block data string, the set that currently
 * owns the block and when it is due back.
 */
public record TempBlockRow(long id, long setId, BlockKey key, String originalData, String owner,
                           long restoreAtMillis) {

}
